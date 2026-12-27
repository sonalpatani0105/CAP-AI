const newsService = require('../services/newsService');
const CurrentAffairs = require('../models/CurrentAffairs');
const store = require('../config/store');

exports.getArticles = async (req, res) => {
  try {
    const {
      category,
      search,
      page = 1,
      limit = 15,
      dateFilter,
      startDate,
      endDate
    } = req.query;

    const result = await newsService.getArticles({
      category,
      search,
      page,
      limit,
      dateFilter,
      startDate,
      endDate
    });

    return res.status(200).json({
      success: true,
      data: result.articles,
      pagination: {
        total: result.total,
        page: result.page,
        pages: result.pages
      }
    });

  } catch (error) {
    console.error('getArticles controller error:', error);

    return res.status(500).json({
      success: false,
      message: 'Failed to retrieve current affairs articles.'
    });
  }
};

exports.getArticleById = async (req, res) => {
  try {
    const { id } = req.params;

    const article = await newsService.getArticleById(id);

    if (!article) {
      return res.status(404).json({
        success: false,
        message: 'Article not found.'
      });
    }

    return res.status(200).json({
      success: true,
      data: article
    });

  } catch (error) {
    console.error('getArticleById error:', error);

    return res.status(500).json({
      success: false,
      message: 'Failed to retrieve article details.'
    });
  }
};

exports.createArticle = async (req, res) => {
  try {
    const {
      title,
      titleHindi,
      summary,
      summaryHindi,
      content,
      contentHindi,
      category,
      source,
      url,
      examRelevance,
      keyFacts,
      tags,
      imageUrl
    } = req.body;

    if (!title || !summary || !content) {
      return res.status(400).json({
        success: false,
        message: 'Title, summary, and content are required.'
      });
    }

    const articleData = {
      title,
      titleHindi: titleHindi || `[हिंदी] ${title}`,
      summary,
      summaryHindi: summaryHindi || `[हिंदी] ${summary}`,
      content,
      contentHindi: contentHindi || `[हिंदी] ${content}`,
      category: category || 'General',
      source: source || 'PIB / Hindu',
      url: url || '',
      examRelevance: examRelevance || 'GS Paper II & III',
      keyFacts: keyFacts || [],
      tags: tags || [],
      imageUrl: imageUrl || '',
      date: new Date()
    };

    let saved;

    const mongoose = require('mongoose');
    if (mongoose.connection.readyState === 1) {
      saved = await CurrentAffairs.create(articleData);
    } else {
      saved = await store.currentAffairs.insertOne(articleData);
    }

    return res.status(201).json({
      success: true,
      message: 'Article published successfully.',
      data: newsService.formatArticle(saved)
    });

  } catch (error) {
    console.error('createArticle error:', error);

    return res.status(500).json({
      success: false,
      message: 'Failed to publish article.'
    });
  }
};

exports.getShortNotesNews = async (req, res) => {
  try {
    const { filter = 'today', customDate } = req.query;
    const istOffset = 5.5 * 60 * 60 * 1000;
    const now = new Date();
    const istNow = new Date(now.getTime() + istOffset);

    const year = istNow.getUTCFullYear();
    const month = istNow.getUTCMonth();
    const day = istNow.getUTCDate();

    let sDate = new Date(Date.UTC(year, month, day, 0, 0, 0, 0));
    let eDate = new Date(Date.UTC(year, month, day, 23, 59, 59, 999));

    switch ((filter || '').toLowerCase()) {
      case 'today':
        break;
      case 'yesterday':
        sDate.setUTCDate(sDate.getUTCDate() - 1);
        eDate.setUTCDate(eDate.getUTCDate() - 1);
        break;
      case 'last2days':
        sDate.setUTCDate(sDate.getUTCDate() - 1);
        break;
      case 'last7days':
        sDate.setUTCDate(sDate.getUTCDate() - 6);
        break;
      case 'custom':
        if (customDate) {
          const c = new Date(customDate);
          sDate = new Date(Date.UTC(c.getUTCFullYear(), c.getUTCMonth(), c.getUTCDate(), 0, 0, 0, 0));
          eDate = new Date(Date.UTC(c.getUTCFullYear(), c.getUTCMonth(), c.getUTCDate(), 23, 59, 59, 999));
        }
        break;
    }

    const startDate = new Date(sDate.getTime() - istOffset);
    const endDate = new Date(eDate.getTime() - istOffset);

    const mongoose = require('mongoose');
    let articles = [];

    if (mongoose.connection.readyState === 1) {
      articles = await CurrentAffairs.find({
        date: { $gte: startDate, $lte: endDate }
      })
        .sort({ date: -1 })
        .lean();
    }

    if (!articles || articles.length === 0) {
      const allNews = await newsService.getArticles({ limit: 50 });
      articles = (allNews.articles || []).filter(item => {
        const itemDate = new Date(item.publishedDate || item.date || Date.now());
        return itemDate >= startDate && itemDate <= endDate;
      });
      if (articles.length === 0 && filter.toLowerCase() === 'today') {
        articles = (allNews.articles || []).slice(0, 15);
      }
    }

    const formatted = articles.map(art => ({
      id: art._id ? art._id.toString() : (art.id || Math.random().toString()),
      headline: art.title || '',
      headlineHindi: art.titleHindi || '',
      category: art.category || 'National',
      publishedDate: art.date ? new Date(art.date).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Kolkata' }) : 'Today',
      shortSummary: art.summary || (art.content ? art.content.substring(0, 220) + '...' : ''),
      shortSummaryHindi: art.summaryHindi || '',
      originalUrl: art.url || '',
      imageUrl: art.imageUrl || ''
    }));

    return res.status(200).json({
      success: true,
      filter,
      count: formatted.length,
      data: formatted
    });
  } catch (error) {
    console.error('getShortNotesNews error:', error);
    return res.status(500).json({
      success: false,
      message: 'Failed to retrieve short notes news.'
    });
  }
};
