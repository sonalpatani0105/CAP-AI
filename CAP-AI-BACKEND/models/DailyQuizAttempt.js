const mongoose = require('mongoose');

const dailyQuizAttemptSchema = new mongoose.Schema(
  {
    userId: {
      type: mongoose.Schema.Types.ObjectId,
      ref: 'User',
      required: true
    },
    quizDateStr: {
      type: String,
      required: true // Matches DailyQuiz dateStr
    },
    status: {
      type: String,
      enum: ['in_progress', 'completed'],
      default: 'in_progress'
    },
    answers: {
      // Keyed by question index (0 to 29) to selected option index
      type: Map,
      of: Number,
      default: {}
    },
    currentQuestionIndex: {
      type: Number,
      default: 0
    },
    score: {
      type: Number,
      default: null
    },
    totalQuestions: {
      type: Number,
      default: 30
    },
    correctAnswers: {
      type: Number,
      default: null
    },
    incorrectAnswers: {
      type: Number,
      default: null
    },
    unattempted: {
      type: Number,
      default: null
    }
  },
  {
    timestamps: true
  }
);

dailyQuizAttemptSchema.index({ userId: 1, quizDateStr: 1 }, { unique: true });

module.exports = mongoose.models.DailyQuizAttempt || mongoose.model('DailyQuizAttempt', dailyQuizAttemptSchema);
