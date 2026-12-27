const axios = require('axios');
const crypto = require('crypto');
const db = require('../config/store');

const GROQ_BASE_URL = 'https://api.groq.com/openai/v1';
const DEFAULT_MODEL = process.env.GROQ_MODEL || 'llama-3.3-70b-versatile';
const FALLBACK_MODEL = 'qwen/qwen3.8-27b';

class GroqService {
  constructor() {
    this.apiKey = process.env.GROQ_API_KEY || '';
    this.model = DEFAULT_MODEL;
  }

  getApiKey() {
    return process.env.GROQ_API_KEY || this.apiKey;
  }

  getModel() {
    return process.env.GROQ_MODEL || this.model;
  }

  createHash(value) {
    return crypto
      .createHash('sha256')
      .update(String(value))
      .digest('hex');
  }

  async callGroq(messages, jsonMode = true, retryWithFallback = true) {
    const apiKey = this.getApiKey();

    if (!apiKey) {
      throw new Error(
        'GROQ_API_KEY is not configured in backend environment variables.'
      );
    }

    const payload = {
      model: this.getModel(),
      messages,
      temperature: 0.3,
      max_tokens: 6000
    };

    if (jsonMode) {
      payload.response_format = { type: 'json_object' };
    }

    try {
      const response = await axios.post(
        `${GROQ_BASE_URL}/chat/completions`,
        payload,
        {
          headers: {
            Authorization: `Bearer ${apiKey}`,
            'Content-Type': 'application/json'
          },
          timeout: 45000
        }
      );

      const content = response.data?.choices?.[0]?.message?.content;

      if (!content) {
        throw new Error('Groq returned an empty response.');
      }

      return jsonMode ? this.parseAndCleanJson(content) : content;

    } catch (err) {
      console.error('Groq API Error:', err.response?.data || err.message);

      const status = err.response?.status;

      if (
        retryWithFallback &&
        (status === 429 || status === 404 || status === 400) &&
        payload.model !== FALLBACK_MODEL
      ) {
        console.warn(`Retrying with fallback model: ${FALLBACK_MODEL}`);

        payload.model = FALLBACK_MODEL;

        try {
          const fallbackResponse = await axios.post(
            `${GROQ_BASE_URL}/chat/completions`,
            payload,
            {
              headers: {
                Authorization: `Bearer ${apiKey}`,
                'Content-Type': 'application/json'
              },
              timeout: 45000
            }
          );

          const content =
            fallbackResponse.data?.choices?.[0]?.message?.content;

          if (!content) {
            throw new Error('Groq fallback model returned an empty response.');
          }

          return jsonMode
            ? this.parseAndCleanJson(content)
            : content;

        } catch (fallbackError) {
          throw this.formatError(fallbackError);
        }
      }

      throw this.formatError(err);
    }
  }

  formatError(err) {
    if (err.response) {
      const status = err.response.status;
      const errorMsg = err.response.data?.error?.message || err.message;

      if (status === 401) {
        return new Error('Invalid Groq API Key. Please verify your credentials.');
      }

      if (status === 429) {
        return new Error('Groq API rate limit reached. Please try again later.');
      }

      if (status === 503 || status === 500) {
        return new Error(
          'Groq AI service is temporarily unavailable. Please retry.'
        );
      }

      return new Error(`Groq API Error (${status}): ${errorMsg}`);
    }

    if (err.code === 'ECONNABORTED' || err.message?.includes('timeout')) {
      return new Error(
        'Groq AI request timed out. Please check your network.'
      );
    }

    return err;
  }

  parseAndCleanJson(raw) {
    if (typeof raw === 'object' && raw !== null) {
      return raw;
    }

    if (typeof raw !== 'string' || !raw.trim()) {
      throw new Error('Groq returned invalid JSON content.');
    }

    let clean = raw.trim();

    clean = clean
      .replace(/^```json\s*/i, '')
      .replace(/^```\s*/, '')
      .replace(/\s*```$/, '');

    try {
      return JSON.parse(clean);
    } catch {
      throw new Error(
        'Groq returned a response that could not be parsed as JSON.'
      );
    }
  }

  async translateArticleContent(title, summary, content) {
    if (!title && !content) {
      return { titleHindi: '', summaryHindi: '', contentHindi: '' };
    }
    const messages = [
      {
        role: 'system',
        content: `You are an expert bilingual news translator and journalist (English to Hindi) specializing in Indian current affairs, UPSC, and competitive exams.
Translate the provided headline, summary, and full content accurately and professionally into Hindi.
Do not invent facts or alter numbers/dates.
Return valid JSON only with no markdown wrapping:
{
  "titleHindi": "...",
  "summaryHindi": "...",
  "contentHindi": "..."
}`
      },
      {
        role: 'user',
        content: `Translate to Hindi:
Title: ${title || ''}
Summary: ${summary || ''}
Content: ${content || ''}`
      }
    ];

    try {
      const res = await this.callGroq(messages, true, true);
      return {
        titleHindi: res.titleHindi || `[हिंदी] ${title || ''}`,
        summaryHindi: res.summaryHindi || `[हिंदी] ${summary || ''}`,
        contentHindi: res.contentHindi || `[हिंदी] ${content || ''}`
      };
    } catch (e) {
      console.warn('Groq translation failed, using fallback:', e.message);
      return {
        titleHindi: `[हिंदी] ${title || ''}`,
        summaryHindi: `[हिंदी] ${summary || ''}`,
        contentHindi: `[हिंदी] ${content || ''}`
      };
    }
  }

  async analyzeNews(article) {
    if (!article || (!article.title && !article.content && !article.description)) {
      throw new Error('A valid news article is required for analysis.');
    }

    const articleText = [
      article.title || '',
      article.category || '',
      article.content || article.description || article.summary || ''
    ].join('\n');

    const messages = [
      {
        role: 'system',
        content: `You are an expert current affairs educator for Indian competitive examinations.

Analyze the exact article supplied by the user.
Every response must be based on the actual article.
Do not reuse generic explanations.
Do not invent facts, dates, statistics or institutions.
If information is unavailable, explicitly mention that.

Return valid JSON only.`
      },
      {
        role: 'user',
        content: `Analyze this specific news article.

Article ID: ${article.id || 'Not available'}
Title: ${article.title || ''}
Category: ${article.category || ''}
Source: ${article.source || ''}
Published Date: ${article.publishedDate || ''}
Content: ${articleText}

Generate a detailed analysis specifically for this article.

Return JSON:
{
  "simpleExplanation": "Specific explanation of this article",
  "keyFacts": ["Fact 1", "Fact 2", "Fact 3", "Fact 4"],
  "examRelevance": "Specific competitive examination relevance",
  "keywords": [
    {
      "term": "Actual keyword",
      "definition": "Accurate definition"
    }
  ],
  "backgroundInfo": "Relevant background information",
  "possibleExamQuestions": [
    "Question 1",
    "Question 2"
  ],
  "quickRevision": "Article-specific revision summary"
}`
      }
    ];

    const result = await this.callGroq(messages, true);

    if (
      !result.simpleExplanation ||
      !Array.isArray(result.keyFacts) ||
      !Array.isArray(result.keywords) ||
      !Array.isArray(result.possibleExamQuestions)
    ) {
      throw new Error('Groq returned incomplete news analysis.');
    }

    return {
      articleId: article.id || null,
      simpleExplanation: result.simpleExplanation,
      keyFacts: result.keyFacts,
      examRelevance: result.examRelevance || '',
      keywords: result.keywords,
      backgroundInfo: result.backgroundInfo || '',
      possibleExamQuestions: result.possibleExamQuestions,
      quickRevision: result.quickRevision || ''
    };
  }

  async generateShortNotes(topic, contextText = '') {
    if (!topic || !String(topic).trim()) {
      throw new Error('A topic is required.');
    }

    const messages = [
      {
        role: 'system',
        content: `You are an expert civil services and competitive exam tutor (UPSC, SSC, Banking).
Analyze the provided news topic and context.
You must output all study notes in ENGLISH, even if the source text is in Hindi or English.
CRITICAL: If the article does not provide enough detail, you must use your general knowledge to explain the underlying topic, background, and concepts for UPSC/competitive exams. For current or changing facts, avoid inventing unsupported details, but ALWAYS generate meaningful, informative, and exam-oriented content for all sections. Do not use generic fallback messages like "not enough information".
Return valid JSON only with no markdown wrapping matching this exact structure:
{
  "title": "${topic.replace(/"/g, '\\"')}",
  "category": "Current Affairs",
  "source": "News Source",
  "publishedDate": "Date",
  "easyExplanation": "Explain the news in simple, student-friendly language (3-4 sentences).",
  "whyInNews": "Explain why the event is currently important and its significance.",
  "backgroundAndContext": "Provide relevant background information and historical/policy context.",
  "importantHighlights": [
    "Highlight important facts, dates, people, places, organisations, schemes, figures"
  ],
  "keyTakeaways": [
    "Key takeaway point 1",
    "Key takeaway point 2"
  ],
  "importantKeywords": [
    {
      "term": "Keyword",
      "definition": "Simple definition of the term"
    }
  ],
  "relatedConcepts": [
    "Directly relevant concept 1",
    "Directly relevant concept 2"
  ],
  "examRelevance": "Explain its importance for competitive examinations (UPSC GS, Prelims/Mains, etc.).",
  "practiceQuestions": [
    {
      "id": "1",
      "question": "MCQ Question text based on the article?",
      "options": ["Option A", "Option B", "Option C", "Option D"],
      "correctIndex": 0,
      "explanation": "Detailed explanation of correct answer.",
      "difficulty": "Medium",
      "category": "Current Affairs",
      "relatedConcept": "Concept"
    }
  ],
  "descriptiveQuestions": [
    "Short/descriptive question 1 for Mains practice.",
    "Short/descriptive question 2 for Mains practice."
  ],
  "quickRevision": [
    "Revision point 1 (concise)",
    "Revision point 2 (concise)",
    "Revision point 3 (concise)",
    "Revision point 4 (concise)",
    "Revision point 5 (concise)",
    "Revision point 6 (concise)"
  ]
}`
      },
      {
        role: 'user',
        content: `Generate comprehensive exam AI Study Notes for:

TOPIC / HEADLINE:
${topic}

ARTICLE / CONTEXT:
${contextText || 'No article context supplied. Provide comprehensive factual notes based on standard civil services knowledge.'}

Remember to output in English and return exact JSON.`
      }
    ];

    const result = await this.callGroq(messages, true);

    if (!result || !result.title || !result.easyExplanation) {
      throw new Error('Groq returned invalid study notes format.');
    }

    return {
      title: result.title || topic,
      category: result.category || 'Current Affairs',
      source: result.source || 'Press Information Bureau (PIB)',
      publishedDate: result.publishedDate || 'Recent',
      easyExplanation: result.easyExplanation || '',
      whyInNews: result.whyInNews || '',
      backgroundAndContext: result.backgroundAndContext || '',
      importantHighlights: Array.isArray(result.importantHighlights) ? result.importantHighlights : [],
      keyTakeaways: Array.isArray(result.keyTakeaways) ? result.keyTakeaways : [],
      importantKeywords: Array.isArray(result.importantKeywords) ? result.importantKeywords : [],
      relatedConcepts: Array.isArray(result.relatedConcepts) ? result.relatedConcepts : [],
      examRelevance: result.examRelevance || '',
      practiceQuestions: Array.isArray(result.practiceQuestions) ? result.practiceQuestions : [],
      descriptiveQuestions: Array.isArray(result.descriptiveQuestions) ? result.descriptiveQuestions : [],
      quickRevision: Array.isArray(result.quickRevision) ? result.quickRevision : []
    };
  }

  async generateQuestions(
    articleText,
    targetExam = 'UPSC',
    count = 5,
    difficulty = 'Medium'
  ) {
    if (!articleText || !String(articleText).trim()) {
      throw new Error('Article text is required.');
    }

    const requestedCount = Number(count);

    if (
      !Number.isInteger(requestedCount) ||
      requestedCount < 1 ||
      requestedCount > 10
    ) {
      throw new Error('Question count must be between 1 and 10.');
    }

    const messages = [
      {
        role: 'system',
        content: `You are an expert Indian competitive examination question setter.

Generate original, accurate and article-specific MCQs.
Every question must test a different concept or fact.
Each question must have exactly four options and one correct answer.
Never generate generic unrelated questions.
Return valid JSON only.`
      },
      {
        role: 'user',
        content: `Generate EXACTLY ${requestedCount} MCQs.

Target examination: ${targetExam}
Difficulty: ${difficulty}

SOURCE MATERIAL:
${articleText}

Return this JSON structure:
{
  "questions": [
    {
      "question": "Question?",
      "options": ["A", "B", "C", "D"],
      "correctIndex": 0,
      "explanation": "Explanation",
      "difficulty": "${difficulty}",
      "category": "Current Affairs",
      "relatedConcept": "Concept"
    }
  ]
}

IMPORTANT:
- Generate exactly ${requestedCount} questions.
- No duplicate questions.
- Use only the supplied material.
- Return all questions in one response.`
      }
    ];

    let questions = [];

    for (let attempt = 1; attempt <= 3; attempt++) {
      let result;

      if (attempt === 1) {
        result = await this.callGroq(messages, true);
      } else {
        result = await this.callGroq([
          ...messages,
          {
            role: 'assistant',
            content: JSON.stringify({ questions })
          },
          {
            role: 'user',
            content: `Previous attempt was incomplete.

Generate exactly ${requestedCount} valid questions.
Return the complete JSON response, not just the missing questions.`
          }
        ], true);
      }

      questions = Array.isArray(result.questions)
        ? result.questions
        : [];

      const validQuestions = questions.filter(q =>
        q.question &&
        Array.isArray(q.options) &&
        q.options.length === 4 &&
        Number.isInteger(q.correctIndex) &&
        q.correctIndex >= 0 &&
        q.correctIndex <= 3 &&
        q.explanation
      );

      const uniqueQuestions = [
        ...new Map(
          validQuestions.map(q => [
            q.question.trim().toLowerCase(),
            q
          ])
        ).values()
      ];

      questions = uniqueQuestions;

      if (questions.length === requestedCount) {
        break;
      }
    }

    if (questions.length !== requestedCount) {
      throw new Error(
        `Could not generate exactly ${requestedCount} valid questions. Received ${questions.length}.`
      );
    }

    const sourceTextHash = this.createHash(articleText);

    for (const question of questions) {
      await db.generatedQuestions.create({
        ...question,
        targetExam,
        sourceTextHash
      });
    }

    return questions;
  }

  async explainQuestion(question, options, selectedOption, correctOption) {
    const messages = [
      {
        role: 'system',
        content: 'You are an educational tutor explaining competitive exam questions. Give clear and accurate conceptual explanations.'
      },
      {
        role: 'user',
        content: `Explain this question:

Question: ${question}
Options: ${options.join(' | ')}
Student Selected: ${selectedOption}
Correct Answer: ${correctOption}

Return JSON:
{
  "isCorrect": ${selectedOption === correctOption},
  "pedagogicalExplanation": "Explain the concept clearly.",
  "whyDistractorsAreWrong": ["Explanation 1", "Explanation 2"],
  "memoryTrick": "A useful memory technique."
}`
      }
    ];

    return await this.callGroq(messages, true);
  }

  async analyzePerformance(quizHistory, topicStats = []) {
    const messages = [
      {
        role: 'system',
        content: `You are an AI learning diagnostic engine for competitive exams.
Below 50%: Weak.
50%-69%: Needs Improvement.
70%-84%: Good.
85% or above: Strong.
Return valid JSON only.`
      },
      {
        role: 'user',
        content: `Analyze this preparation data:

Topic Statistics: ${JSON.stringify(topicStats)}
Recent Quiz History: ${JSON.stringify((quizHistory || []).slice(0, 5))}

Return JSON:
{
  "overallVerdict": "Summary of student readiness.",
  "weakTopics": ["Topic 1"],
  "strongTopics": ["Topic 2"],
  "repeatedMistakePatterns": ["Pattern 1"],
  "actionableAdvice": ["Step 1", "Step 2", "Step 3"]
}`
      }
    ];

    return await this.callGroq(messages, true);
  }

  async generateRevision(topic, weakConcepts = [], previousAccuracy = 45) {
    if (!topic || !String(topic).trim()) {
      throw new Error('A revision topic is required.');
    }

    const concepts = Array.isArray(weakConcepts) ? weakConcepts : [];

    const cacheKey = this.createHash(JSON.stringify({
      topic: String(topic).trim().toLowerCase(),
      weakConcepts: concepts,
      previousAccuracy
    }));

    const cached = await db.revisions.findOne({ cacheKey });

    if (cached) {
      return { ...cached, cached: true };
    }

    const conceptsStr = concepts.length
      ? concepts.join(', ')
      : 'Fundamental concepts';

    const messages = [
      {
        role: 'system',
        content: `You are an expert personalized revision coach for Indian competitive examinations.

The student's topic is: ${topic}
Previous accuracy: ${previousAccuracy}%
Weak concepts: ${conceptsStr}

Generate accurate, exam-oriented revision material.

STRICT OUTPUT RULES:
1. Return one valid JSON object only.
2. Do not use Markdown or code fences.
3. Every JSON key and string value must use double quotes.
4. Never leave a string quotation mark unclosed.
5. Use valid JSON numbers and booleans.
6. Do not include comments or trailing commas.
7. Generate exactly 10 different MCQs.
8. Every question must have exactly 4 options.
9. correctIndex must be an integer from 0 to 3.
10. Questions must target the student's weak concepts.
11. Do not invent current affairs statistics or unsupported facts.

Before returning, verify that the complete response is valid JSON and contains exactly 10 questions.`
      },
      {
        role: 'user',
        content: `Create a personalized revision pack.

Topic: ${topic}
Weak concepts: ${conceptsStr}
Previous accuracy: ${previousAccuracy}%

Return exactly this JSON structure:

{
  "topic": "Topic name",
  "explanation": "Detailed but easy-to-understand conceptual revision notes.",
  "keyFacts": [
    "Fact 1",
    "Fact 2",
    "Fact 3",
    "Fact 4"
  ],
  "questions": [
    {
      "question": "Question text?",
      "options": [
        "Option A",
        "Option B",
        "Option C",
        "Option D"
      ],
      "correctIndex": 0,
      "explanation": "Explain why the correct answer is right."
    }
  ]
}

The questions array must contain exactly 10 unique questions.
Return all 10 questions in the same JSON object.`
    }
    ];

    const result = await this.callGroq(messages, true);

    if (
      !result.explanation ||
      !Array.isArray(result.keyFacts) ||
      !Array.isArray(result.questions)
    ) {
      throw new Error(
        'Groq returned incomplete revision content. Please retry.'
      );
    }

    if (result.questions.length !== 10) {
      throw new Error(
        `Expected 10 revision questions, received ${result.questions.length}.`
      );
    }

    for (const q of result.questions) {
      if (
        !q.question ||
        !Array.isArray(q.options) ||
        q.options.length !== 4 ||
        !Number.isInteger(q.correctIndex) ||
        q.correctIndex < 0 ||
        q.correctIndex > 3 ||
        !q.explanation
      ) {
        throw new Error(
          'Groq returned an invalid revision question format. Please retry.'
        );
      }
      q.category = q.category || topic;
      q.relatedConcept = q.relatedConcept || concepts[0] || topic;
      q.difficulty = q.difficulty || "Medium";
    }

    const record = {
      topic,
      cacheKey,
      concepts,
      explanation: result.explanation,
      keyFacts: result.keyFacts,
      questions: result.questions,
      previousAccuracy,
      currentAccuracy: 0,
      masteryUpdated: false
    };

    await db.revisions.create(record);

    return record;
  }
}

module.exports = new GroqService();
