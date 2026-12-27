const axios = require('axios');
const CurrentAffairs = require('../models/CurrentAffairs');
const groqService = require('./groqService');

// Lang=2 is English feed for PIB RSS (Lang=1 is Hindi)
const PIB_RSS_URL = 'https://pib.gov.in/RssMain.aspx?ModId=6&Lang=2&Regid=3';
const CACHE_TTL_MS = 30 * 60 * 1000;
const MAX_ARTICLES = 200;
const LATEST_FEED_LIMIT = 15;

let cachedArticles = [];
let lastFetchedAt = 0;
let refreshPromise = null;

function decodeXml(value = '') {
  return value
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1')
    .replace(/<[^>]+>/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/\s+/g, ' ')
    .trim();
}

function readTag(xml, tag) {
  const match = xml.match(
    new RegExp(`<${tag}(?:\\s[^>]*)?>([\\s\\S]*?)<\\/${tag}>`, 'i')
  );
  return match ? decodeXml(match[1]) : '';
}

function toCategory(title, description) {
  const text = `${title} ${description}`.toLowerCase();

  if (/rbi|bank|repo rate|monetary|sbi|ibps|hdfc/.test(text))
    return 'Banking';

  if (/economy|gdp|inflation|tax|finance|budget|export|import/.test(text))
    return 'Economy';

  if (/defence|defense|army|navy|air force|missile|drdo|military/.test(text))
    return 'Defence';

  if (/scheme|yojana|mission|pradhan mantri|pmkisan|subsidy/.test(text))
    return 'Government Schemes';

  if (/climate|environment|solar|renewable|forest|wildlife|pollution|greenhouse/.test(text))
    return 'Environment';

  if (/sport|cricket|olympic|football|tennis|badminton|championship|tournament/.test(text))
    return 'Sports';

  return 'National';
}

function parsePibFeed(xml) {
  const items = [...xml.matchAll(/<item(?:\s[^>]*)?>([\s\S]*?)<\/item>/gi)];
  const now = Date.now();

  return items.map(match => {
    const item = match[1];

    const title = readTag(item, 'title');
    // Accept only English headlines
    if (/[ऀ-ॿ]/.test(title)) return null;
    const summary = readTag(item, 'description');
    const link = readTag(item, 'link');
    const pubDate = readTag(item, 'pubDate');

    const parsedDate = pubDate ? new Date(pubDate) : new Date(now);

    if (!title || !link || !/^https?:\/\//i.test(link))
      return null;

    const date = Number.isNaN(parsedDate.getTime())
      ? new Date(now)
      : parsedDate;

    const cleanSummary = summary || title;
    const providerId = `pib_${Buffer.from(link).toString('base64url').slice(0, 32)}`;

    return {
      providerId,
      id: providerId,
      title,
      summary: cleanSummary,
      content: `${title}\n\n${cleanSummary}\n\nSource: Press Information Bureau (PIB).`,
      category: toCategory(title, cleanSummary),
      source: 'Press Information Bureau (PIB)',
      date,
      url: link,
      examRelevance: 'Indian current affairs for UPSC/Civil Services.',
      keyFacts: [],
      tags: ['India', 'Current Affairs'],
      imageUrl: ''
    };
  })
    .filter(Boolean)
    .sort((a, b) => b.date - a.date)
    .slice(0, MAX_ARTICLES);
}

function getIstDateRange(dateFilter, startDateStr, endDateStr) {
  if (!dateFilter || dateFilter.toLowerCase() === 'all') return null;

  const istOffset = 5.5 * 60 * 60 * 1000;
  const now = new Date();
  const istNow = new Date(now.getTime() + istOffset);

  const year = istNow.getUTCFullYear();
  const month = istNow.getUTCMonth();
  const day = istNow.getUTCDate();

  let sDate = new Date(Date.UTC(year, month, day, 0, 0, 0, 0));
  let eDate = new Date(Date.UTC(year, month, day, 23, 59, 59, 999));

  switch (dateFilter.toLowerCase()) {
    case 'today':
      break;
    case 'yesterday':
      sDate.setUTCDate(sDate.getUTCDate() - 1);
      eDate.setUTCDate(eDate.getUTCDate() - 1);
      break;
    case 'last2days':
      sDate.setUTCDate(sDate.getUTCDate() - 1);
      break;
    case 'last5days':
      sDate.setUTCDate(sDate.getUTCDate() - 4);
      break;
    case 'last7days':
      sDate.setUTCDate(sDate.getUTCDate() - 6);
      break;
    case 'custom':
      if (startDateStr) {
        const s = new Date(startDateStr);
        sDate = new Date(Date.UTC(s.getUTCFullYear(), s.getUTCMonth(), s.getUTCDate(), 0, 0, 0, 0));
      }
      if (endDateStr) {
        const e = new Date(endDateStr);
        eDate = new Date(Date.UTC(e.getUTCFullYear(), e.getUTCMonth(), e.getUTCDate(), 23, 59, 59, 999));
      }
      break;
    default:
      return null;
  }

  const queryStart = new Date(sDate.getTime() - istOffset);
  const queryEnd = new Date(eDate.getTime() - istOffset);

  return { queryStart, queryEnd };
}

class NewsService {

  async refreshDailyNews(force = false) {
    if (
      !force &&
      cachedArticles.length &&
      Date.now() - lastFetchedAt < CACHE_TTL_MS
    ) {
      return cachedArticles;
    }

    if (refreshPromise) return refreshPromise;

    refreshPromise = (async () => {
      let articles = [];
      try {
        let pageToken = null;
        let fetchedResults = [];

        // 1. Fetch from NewsData.io (Just 1 page, ~10 articles) to avoid flooding the DB
        for (let i = 0; i < 1; i++) {
          try {
            const response = await axios.get('https://newsdata.io/api/1/news', {
              params: {
                apikey: process.env.NEWS_API_KEY,
                country: 'in',
                language: 'en',
                category: 'top,business,politics,environment,sports',
                size: 10,
                page: pageToken
              },
              timeout: 10000
            });
            if (response.data && response.data.results) {
              fetchedResults.push(...response.data.results);
            }
            pageToken = response.data?.nextPage;
            if (!pageToken) break;
          } catch (e) {
            console.warn('NewsData.io fetch error:', e.response?.data || e.message);
            break;
          }
        }

        articles = fetchedResults.map(item => ({
          providerId: item.article_id || item.id || item.link,
          title: item.title || '',
          summary: item.description || '',
          content: item.content || item.description || '',
          category: toCategory(item.title || '', item.description || ''),
          source: item.source_name || item.source_id || 'NewsData.io',
          url: item.link || '',
          date: item.pubDate ? new Date(item.pubDate) : new Date(),
          examRelevance: 'Indian current affairs for competitive exams.',
          keyFacts: [],
          tags: ['India', 'Current Affairs'],
          imageUrl: item.image_url || ''
        }));

        // 2. Fetch from The Hindu RSS
        try {
          const hinduRes = await axios.get('https://www.thehindu.com/news/national/feeder/default.rss', { timeout: 15000 });
          const items = [...hinduRes.data.matchAll(/<item>([\s\S]*?)<\/item>/gi)].slice(0, 15);
          const hinduArticles = items.map(match => {
            const i = match[1];
            const title = i.match(/<title><!\[CDATA\[(.*?)\]\]><\/title>/)?.[1];
            const summary = i.match(/<description><!\[CDATA\[(.*?)\]\]><\/description>/)?.[1];
            const link = i.match(/<link><!\[CDATA\[(.*?)\]\]><\/link>/)?.[1];
            const pubDate = i.match(/<pubDate><!\[CDATA\[(.*?)\]\]><\/pubDate>/)?.[1];

            if (!title || !link) return null;
            return {
              providerId: `hindu_${Buffer.from(link).toString('base64url').slice(0, 32)}`,
              title,
              summary: summary || '',
              content: summary || title,
              category: toCategory(title, summary || ''),
              source: 'The Hindu',
              url: link,
              date: pubDate ? new Date(pubDate) : new Date(),
              examRelevance: 'Indian current affairs for competitive exams.',
              keyFacts: [],
              tags: ['India', 'Current Affairs'],
              imageUrl: ''
            };
          }).filter(Boolean);

          articles.push(...hinduArticles);
        } catch (e) {
          console.warn('The Hindu RSS fetch error:', e.message);
        }

        // 3. Filter valid English articles
        articles = articles.filter(item =>
          item.title &&
          item.url &&
          !/[ऀ-ॿ]/.test(item.title)
        );

      } catch (err) {
        console.warn('PIB RSS fetch error, falling back to DB/Cache:', err.message);
      }

      const mongoose = require('mongoose');
      if (mongoose.connection.readyState === 1) {
        // Remove old Hindi-contaminated database documents so they re-fetch as English from Lang=2
//        await CurrentAffairs.deleteMany({ title: /[ऀ-ॿ]/ }).catch(() => {});

        if (!articles.length) {
          const dbDocs = await CurrentAffairs.find().sort({ date: -1 }).limit(MAX_ARTICLES).lean();
          articles = dbDocs.map(doc => this.formatArticle(doc));
        }

        for (const article of articles) {
          try {
            let doc = await CurrentAffairs.findOne({ $or: [{ providerId: article.providerId }, { url: article.url }] });

            // Generate or get Hindi translation (Disabled to save API calls and enforce English-only)
            if (!doc || !doc.titleHindi) {
              article.titleHindi = '';
              article.summaryHindi = '';
              article.contentHindi = '';
            } else {
              article.titleHindi = doc.titleHindi;
              article.summaryHindi = doc.summaryHindi;
              article.contentHindi = doc.contentHindi;
            }

            // Always upsert with English title from Lang=2 feed
            doc = await CurrentAffairs.findOneAndUpdate(
              { url: article.url },
              {
                $set: {
                  providerId: article.providerId,
                  title: article.title,
                  titleHindi: article.titleHindi,
                  summary: article.summary,
                  summaryHindi: article.summaryHindi,
                  content: article.content,
                  contentHindi: article.contentHindi,
                  category: article.category,
                  source: article.source,
                  date: article.date,
                  url: article.url,
                  examRelevance: article.examRelevance,
                  keyFacts: article.keyFacts,
                  tags: article.tags,
                  imageUrl: article.imageUrl
                }
              },
              { upsert: true, new: true }
            );

            article.id = doc._id.toString();
          } catch (transErr) {
            console.warn('Translation/Upsert warning for article:', transErr.message);
          }
        }

        const dbDocs = await CurrentAffairs.find().sort({ date: -1 }).limit(MAX_ARTICLES).lean();
        if (dbDocs.length) {
          articles = dbDocs.map(doc => this.formatArticle(doc));
        }
      }

      if (!articles.length) {
        throw new Error('No current affairs articles available from PIB or Database.');
      }

      cachedArticles = articles;
      lastFetchedAt = Date.now();
      return cachedArticles;
    })();

    try {
      return await refreshPromise;
    } finally {
      refreshPromise = null;
    }
  }

  async getArticles({ category, search, page = 1, limit = LATEST_FEED_LIMIT, dateFilter, startDate, endDate } = {}) {
    const mongoose = require('mongoose');
    const pageNumber = Math.max(1, Number(page) || 1);
    const pageSize = Math.min(50, Math.max(1, Number(limit) || LATEST_FEED_LIMIT));
    const skip = (pageNumber - 1) * pageSize;

    const range = getIstDateRange(dateFilter, startDate, endDate);

    if (mongoose.connection.readyState === 1) {
      let query = {};

      if (range) {
        query.date = { $gte: range.queryStart, $lte: range.queryEnd };
      }

      if (category && category !== 'All' && category !== 'all') {
        query.category = new RegExp(`^${category.trim()}$`, 'i');
      }

      if (search) {
        const term = search.trim();
        query.$or = [
          { title: new RegExp(term, 'i') },
          { summary: new RegExp(term, 'i') },
          { content: new RegExp(term, 'i') }
        ];
      }

      // Strict English-only filter (No Hindi script allowed)
      query.title = { $not: /[ऀ-ॿ]/ };

      const total = await CurrentAffairs.countDocuments(query);
      const dbDocs = await CurrentAffairs.find(query)
        .sort({ date: -1 })
        .skip(skip)
        .limit(pageSize)
        .lean();

      return {
        articles: dbDocs.map(doc => this.formatArticle(doc)),
        total,
        page: pageNumber,
        pages: Math.ceil(total / pageSize)
      };
    }

    // Fallback to cache if Mongo is down
    let articles;
    try {
      articles = await this.refreshDailyNews(true);
    } catch (error) {
      console.error('News refresh failed:', error.message);
      articles = cachedArticles;
    }

    let filtered = [...articles].sort((a, b) => new Date(b.publishedAt || b.date) - new Date(a.publishedAt || a.date));

    if (range) {
      filtered = filtered.filter(article => {
        const itemDate = new Date(article.publishedAt || article.date || Date.now());
        return itemDate >= range.queryStart && itemDate <= range.queryEnd;
      });
    }

    if (category && category !== 'All') {
      filtered = filtered.filter(article =>
        (article.category || '').toLowerCase() === category.toLowerCase() ||
        (article.category || '').replace(/\s+/g, '').toLowerCase() === category.replace(/\s+/g, '').toLowerCase()
      );
    }

    if (search) {
      const term = search.toLowerCase();
      filtered = filtered.filter(article =>
        `${article.title} ${article.summary} ${article.content}`
          .toLowerCase()
          .includes(term)
      );
    }

    const start = (pageNumber - 1) * pageSize;

    return {
      articles: filtered.slice(start, start + pageSize),
      total: filtered.length,
      page: pageNumber,
      pages: Math.ceil(filtered.length / pageSize)
    };
  }

  async getArticleById(id) {
    if (!id) return null;
    const mongoose = require('mongoose');

    if (mongoose.connection.readyState === 1) {
      let doc = null;
      if (mongoose.Types.ObjectId.isValid(id)) {
        doc = await CurrentAffairs.findById(id).lean();
      }
      if (!doc) {
        doc = await CurrentAffairs.findOne({ $or: [{ providerId: id }, { url: id }, { _id: id }] }).lean().catch(() => null);
      }
      if (doc) return this.formatArticle(doc);
    }

    const articles = await this.refreshDailyNews().catch(() => cachedArticles);
    return articles.find(article =>
      article.id === id || article.providerId === id || article.url === id
    ) || null;
  }

  formatArticle(doc) {
    const id = doc._id?.toString() || doc.id || '';
    const title = doc.title || '';
    const titleHindi = doc.titleHindi || `[हिंदी] ${title}`;
    const summary = doc.summary || doc.description || '';
    const summaryHindi = doc.summaryHindi || `[हिंदी] ${summary}`;
    const content = doc.content || summary;
    const contentHindi = doc.contentHindi || `[हिंदी] ${content}`;
    const publishedAt = doc.date || doc.createdAt || new Date();

    return {
      id,
      providerId: doc.providerId || id,
      title,
      titleHindi,
      summary,
      summaryHindi,
      content,
      contentHindi,
      category: doc.category || 'National',
      source: doc.source || 'Press Information Bureau (PIB)',
      imageUrl: doc.imageUrl || '',
      url: doc.url || '',
      publishedAt,
      examRelevance: doc.examRelevance || 'GS Paper II & III',
      keyFacts: doc.keyFacts || [],
      tags: doc.tags || []
    };
  }
}

module.exports = new NewsService();
