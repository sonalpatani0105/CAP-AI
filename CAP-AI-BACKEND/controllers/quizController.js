const QuizAttempt = require('../models/QuizAttempt');
const UserPerformance = require('../models/UserPerformance');
const DailyQuiz = require('../models/DailyQuiz');
const DailyQuizAttempt = require('../models/DailyQuizAttempt');
const CurrentAffairs = require('../models/CurrentAffairs');
const store = require('../config/store');
const groqService = require('../services/groqService');

function getIstDateStr() {
  const istOffset = 5.5 * 60 * 60 * 1000;
  const istTime = new Date(Date.now() + istOffset);
  return istTime.toISOString().split('T')[0];
}

async function generateDailyQuiz(dateStr) {
  // Check if it already exists
  let quiz = await DailyQuiz.findOne({ dateStr });
  if (quiz) return quiz;

  // Fetch today's news
  const istOffset = 5.5 * 60 * 60 * 1000;
  const parts = dateStr.split('-');
  const year = parseInt(parts[0], 10);
  const month = parseInt(parts[1], 10) - 1;
  const day = parseInt(parts[2], 10);

  const sDate = new Date(Date.UTC(year, month, day, 0, 0, 0, 0));
  const eDate = new Date(Date.UTC(year, month, day, 23, 59, 59, 999));

  const queryStart = new Date(sDate.getTime() - istOffset);
  const queryEnd = new Date(eDate.getTime() - istOffset);

  const newsList = await CurrentAffairs.find({
    date: { $gte: queryStart, $lte: queryEnd },
    title: { $not: /[ऀ-ॿ]/ } // English only
  }).sort({ date: -1 }).limit(100).lean();

  if (newsList.length < 5) {
    throw new Error('Not enough news available today to generate a quiz. Please try again later.');
  }

  // Use Groq to generate 30 questions
  const newsContext = newsList.map(n => `Title: ${n.title}\nCategory: ${n.category}\nSummary: ${n.summary}`).join('\n\n');
  const prompt = `Based on the following news articles, generate exactly 30 multiple-choice questions.
Ensure they are suitable for competitive exams like UPSC, Banking, SSC.
Provide the output strictly as a JSON array of objects.
Each object must have the following exact fields:
- "question": (String) The question text
- "options": (Array of exactly 4 strings) The choices
- "correctIndex": (Number) 0, 1, 2, or 3
- "explanation": (String) Short explanation of the correct answer
- "category": (String) One of: National, Economy, Banking, Sports, Defence, Government Schemes, Environment
- "source": (String) The news title reference

If there is not enough varied news for 30 questions, you must still generate exactly 30 questions by creating different questions from the provided news. Do not return less than 30.

News Articles:
${newsContext.substring(0, 15000)} // Truncating to avoid token limits, 15k chars is ~3.5k tokens
`;

  try {
    const aiResponse = await groqService.callGroq([{ role: 'user', content: prompt }], true);
    let generatedQuestions = [];

    // groqService.callGroq with jsonMode=true already parses the JSON and returns an object/array
    if (Array.isArray(aiResponse)) {
      generatedQuestions = aiResponse;
    } else if (aiResponse && Array.isArray(aiResponse.questions)) {
      generatedQuestions = aiResponse.questions;
    } else if (typeof aiResponse === 'string') {
      try {
        const parsed = JSON.parse(aiResponse);
        generatedQuestions = Array.isArray(parsed) ? parsed : (parsed.questions || []);
      } catch (e) {
        throw new Error("Failed to parse JSON string from AI response");
      }
    } else {
      throw new Error("AI did not return a valid array of questions");
    }

    // Trim to 30 or pad if needed? The AI was instructed exactly 30.
    if (generatedQuestions.length < 5) {
       throw new Error('AI generated too few questions.');
    }

    // Ensure all required fields exist
    generatedQuestions = generatedQuestions.map(q => ({
      question: q.question || 'Question text missing',
      options: (Array.isArray(q.options) && q.options.length === 4) ? q.options : ['A', 'B', 'C', 'D'],
      correctIndex: (typeof q.correctIndex === 'number' && q.correctIndex >= 0 && q.correctIndex <= 3) ? q.correctIndex : 0,
      explanation: q.explanation || 'No explanation provided',
      category: q.category || 'General',
      source: q.source || 'News'
    }));

    // Save to DB
    quiz = await DailyQuiz.findOneAndUpdate(
      { dateStr },
      { questions: generatedQuestions },
      { upsert: true, new: true, setDefaultsOnInsert: true }
    );

    return quiz;
  } catch (err) {
    console.error('Failed to generate daily quiz:', err);
    throw err;
  }
}

/**
 * POST /api/quiz/submit or POST /api/user/quiz-attempt
 * Records a quiz attempt and automatically updates user performance & weakness profiles.
 */
exports.submitQuiz = async (req, res) => {
  try {
    const userId = req.user.userId;
    const { topic, score, totalQuestions, examType = 'General', answers = [] } = req.body;

    if (!topic || score === undefined || !totalQuestions) {
      return res.status(400).json({
        success: false,
        message: 'Topic, score, and totalQuestions are required.'
      });
    }

    const numericScore = Number(score);
    const numericTotal = Number(totalQuestions);
    const accuracy = numericTotal > 0 ? (numericScore / numericTotal) * 100 : 0;

    const attemptDoc = {
      userId,
      topic,
      score: numericScore,
      totalQuestions: numericTotal,
      accuracy,
      examType,
      answers,
      createdAt: new Date()
    };

    if (store.isMongoActive()) {
      await QuizAttempt.create(attemptDoc);
    } else {
      await store.quizAttempts.insertOne(attemptDoc);
    }

    // Update User Performance Metrics
    await updateUserPerformance(userId, topic, numericScore, numericTotal);

    return res.status(200).json({
      success: true,
      message: 'Quiz attempt recorded and performance metrics updated successfully.',
      accuracy: Math.round(accuracy * 10) / 10
    });
  } catch (error) {
    console.error('Quiz submit error:', error);
    return res.status(500).json({
      success: false,
      message: error.message || 'Failed to record quiz attempt.'
    });
  }
};

/**
 * GET /api/quiz/history
 * Returns the authenticated user's past quiz submissions.
 */
exports.getQuizHistory = async (req, res) => {
  try {
    const userId = req.user.userId;
    let attempts;

    if (store.isMongoActive()) {
      attempts = await QuizAttempt.find({ userId }).sort({ createdAt: -1 }).limit(20).lean();
    } else {
      const all = await store.quizAttempts.find({ userId });
      attempts = all.reverse().slice(0, 20);
    }

    return res.status(200).json({
      success: true,
      data: attempts
    });
  } catch (error) {
    return res.status(500).json({
      success: false,
      message: 'Failed to retrieve quiz history.'
    });
  }
};

/**
 * Helper to update cumulative performance and detect weaknesses
 */
async function updateUserPerformance(userId, topic, score, total) {
  let perf;
  if (store.isMongoActive()) {
    perf = await UserPerformance.findOne({ userId });
  } else {
    perf = await store.userPerformances.findOne({ userId });
  }

  if (!perf) {
    perf = {
      userId,
      totalAttempted: total,
      totalCorrect: score,
      overallAccuracy: total > 0 ? (score / total) * 100 : 0,
      topicStats: [
        {
          topic,
          attempted: total,
          correct: score,
          accuracy: total > 0 ? (score / total) * 100 : 0,
          masteryLevel: score / total >= 0.75 ? 'Strong' : score / total < 0.5 ? 'Need Focus' : 'Moderate'
        }
      ],
      weakTopics: (score / total) < 0.5 ? [topic] : [],
      strongTopics: (score / total) >= 0.75 ? [topic] : [],
      streakDays: 1,
      lastActiveDate: new Date(),
      bookmarks: [],
      articlesReadCount: 1
    };

    if (store.isMongoActive()) {
      await UserPerformance.create(perf);
    } else {
      await store.userPerformances.insertOne(perf);
    }
    return;
  }

  // Update existing stats
  const newAttempted = (perf.totalAttempted || 0) + total;
  const newCorrect = (perf.totalCorrect || 0) + score;
  const overallAcc = newAttempted > 0 ? (newCorrect / newAttempted) * 100 : 0;

  const topicList = perf.topicStats || [];
  const existingTopicIdx = topicList.findIndex(t => t.topic.toLowerCase() === topic.toLowerCase());

  if (existingTopicIdx !== -1) {
    const t = topicList[existingTopicIdx];
    t.attempted += total;
    t.correct += score;
    t.accuracy = t.attempted > 0 ? (t.correct / t.attempted) * 100 : 0;
    t.masteryLevel = t.accuracy >= 75 ? 'Strong' : t.accuracy < 50 ? 'Need Focus' : 'Moderate';
    topicList[existingTopicIdx] = t;
  } else {
    topicList.push({
      topic,
      attempted: total,
      correct: score,
      accuracy: total > 0 ? (score / total) * 100 : 0,
      masteryLevel: score / total >= 0.75 ? 'Strong' : score / total < 0.5 ? 'Need Focus' : 'Moderate'
    });
  }

  // Recalculate weak and strong topics
  const weakTopics = topicList.filter(t => t.accuracy < 50).map(t => t.topic);
  const strongTopics = topicList.filter(t => t.accuracy >= 75).map(t => t.topic);

  const updates = {
    totalAttempted: newAttempted,
    totalCorrect: newCorrect,
    overallAccuracy: Math.round(overallAcc * 10) / 10,
    topicStats: topicList,
    weakTopics,
    strongTopics,
    lastActiveDate: new Date()
  };

  if (store.isMongoActive()) {
    await UserPerformance.updateOne({ userId }, { $set: updates });
  } else {
    await store.userPerformances.updateOne({ userId }, updates);
  }
}

// ============================================
// Daily Current Affairs Quiz Endpoints
// ============================================

exports.getDailyQuizStatus = async (req, res) => {
  try {
    const userId = req.user.userId;
    const dateStr = getIstDateStr();

    // Check if quiz exists for today
    const quiz = await DailyQuiz.findOne({ dateStr }).lean();
    const hasSufficientNews = true; // We will attempt to generate if missing when they click "Start"

    let status = 'not_attempted';
    let score = null;
    let attempt = null;

    if (quiz) {
      attempt = await DailyQuizAttempt.findOne({ userId, quizDateStr: dateStr }).lean();
      if (attempt) {
        status = attempt.status;
        if (status === 'completed') {
          score = attempt.score;
        }
      }
    }

    return res.status(200).json({
      success: true,
      date: dateStr,
      status,
      score,
      totalQuestions: quiz ? quiz.questions.length : 30,
      hasSufficientNews
    });
  } catch (error) {
    console.error('getDailyQuizStatus error:', error);
    return res.status(500).json({ success: false, message: 'Failed to check quiz status.' });
  }
};

exports.startDailyQuiz = async (req, res) => {
  try {
    const userId = req.user.userId;
    const dateStr = getIstDateStr();

    // 1. Ensure Quiz exists
    let quiz;
    try {
      quiz = await generateDailyQuiz(dateStr);
    } catch (err) {
      return res.status(400).json({ success: false, message: err.message });
    }

    // 2. Ensure Attempt exists
    let attempt = await DailyQuizAttempt.findOne({ userId, quizDateStr: dateStr });
    if (!attempt) {
      attempt = await DailyQuizAttempt.create({
        userId,
        quizDateStr: dateStr,
        status: 'in_progress',
        answers: {},
        currentQuestionIndex: 0,
        totalQuestions: quiz.questions.length
      });
    }

    // 3. Prepare questions without correctIndex and explanation
    const questionsForClient = quiz.questions.map((q, idx) => ({
      id: idx,
      question: q.question,
      options: q.options,
      category: q.category,
      source: q.source
    }));

    return res.status(200).json({
      success: true,
      quizDate: dateStr,
      status: attempt.status,
      currentQuestionIndex: attempt.currentQuestionIndex,
      answers: attempt.answers,
      questions: questionsForClient
    });
  } catch (error) {
    console.error('startDailyQuiz error:', error);
    return res.status(500).json({ success: false, message: 'Failed to start quiz.' });
  }
};

exports.saveDailyQuizProgress = async (req, res) => {
  try {
    const userId = req.user.userId;
    const { answers, currentQuestionIndex } = req.body;
    const dateStr = getIstDateStr();

    const attempt = await DailyQuizAttempt.findOne({ userId, quizDateStr: dateStr });
    if (!attempt || attempt.status === 'completed') {
      return res.status(400).json({ success: false, message: 'Cannot save progress. Quiz not started or already completed.' });
    }

    attempt.answers = answers || attempt.answers;
    if (currentQuestionIndex !== undefined) {
      attempt.currentQuestionIndex = currentQuestionIndex;
    }

    await attempt.save();

    return res.status(200).json({ success: true, message: 'Progress saved' });
  } catch (error) {
    console.error('saveDailyQuizProgress error:', error);
    return res.status(500).json({ success: false, message: 'Failed to save progress.' });
  }
};

exports.submitDailyQuiz = async (req, res) => {
  try {
    const userId = req.user.userId;
    const { answers } = req.body; // Map of question index -> selected option index
    const dateStr = getIstDateStr();

    const quiz = await DailyQuiz.findOne({ dateStr });
    if (!quiz) {
      return res.status(404).json({ success: false, message: 'Quiz not found' });
    }

    let attempt = await DailyQuizAttempt.findOne({ userId, quizDateStr: dateStr });
    if (!attempt) {
      return res.status(400).json({ success: false, message: 'Quiz attempt not started.' });
    }
    if (attempt.status === 'completed') {
      return res.status(400).json({ success: false, message: 'Quiz already submitted.' });
    }

    const finalAnswers = answers || attempt.answers;
    let correct = 0;
    let incorrect = 0;
    let unattempted = 0;

    quiz.questions.forEach((q, idx) => {
      const selected = finalAnswers[idx.toString()];
      if (selected === undefined || selected === null) {
        unattempted++;
      } else if (Number(selected) === q.correctIndex) {
        correct++;
      } else {
        incorrect++;
      }
    });

    attempt.answers = finalAnswers;
    attempt.status = 'completed';
    attempt.score = correct;
    attempt.correctAnswers = correct;
    attempt.incorrectAnswers = incorrect;
    attempt.unattempted = unattempted;
    attempt.totalQuestions = quiz.questions.length;

    await attempt.save();

    // Update global performance
    await updateUserPerformance(userId, 'Daily Current Affairs', correct, quiz.questions.length);

    return res.status(200).json({
      success: true,
      message: 'Quiz submitted successfully',
      result: {
        totalQuestions: attempt.totalQuestions,
        correctAnswers: attempt.correctAnswers,
        incorrectAnswers: attempt.incorrectAnswers,
        unattempted: attempt.unattempted,
        score: attempt.score,
        percentage: Math.round((attempt.score / attempt.totalQuestions) * 100)
      }
    });
  } catch (error) {
    console.error('submitDailyQuiz error:', error);
    return res.status(500).json({ success: false, message: 'Failed to submit quiz.' });
  }
};

exports.getDailyQuizResult = async (req, res) => {
  try {
    const userId = req.user.userId;
    const { dateStr } = req.params;

    const attempt = await DailyQuizAttempt.findOne({ userId, quizDateStr: dateStr }).lean();
    if (!attempt || attempt.status !== 'completed') {
      return res.status(404).json({ success: false, message: 'Result not found or quiz not completed.' });
    }

    const quiz = await DailyQuiz.findOne({ dateStr }).lean();

    // Format for review
    const reviewData = quiz.questions.map((q, idx) => {
      const selected = attempt.answers[idx.toString()];
      return {
        id: idx,
        question: q.question,
        options: q.options,
        correctIndex: q.correctIndex,
        explanation: q.explanation,
        category: q.category,
        source: q.source,
        selectedOption: selected !== undefined ? selected : null,
        isCorrect: selected !== undefined && Number(selected) === q.correctIndex
      };
    });

    return res.status(200).json({
      success: true,
      date: dateStr,
      totalQuestions: attempt.totalQuestions,
      correctAnswers: attempt.correctAnswers,
      incorrectAnswers: attempt.incorrectAnswers,
      unattempted: attempt.unattempted,
      score: attempt.score,
      percentage: Math.round((attempt.score / attempt.totalQuestions) * 100),
      review: reviewData
    });
  } catch (error) {
    console.error('getDailyQuizResult error:', error);
    return res.status(500).json({ success: false, message: 'Failed to fetch result.' });
  }
};
