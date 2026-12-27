const mongoose = require('mongoose');

const dailyQuizSchema = new mongoose.Schema(
  {
    dateStr: {
      type: String,
      required: true,
      unique: true // Format: 'YYYY-MM-DD'
    },
    questions: [
      {
        question: { type: String, required: true },
        options: [{ type: String, required: true }],
        correctIndex: { type: Number, required: true },
        explanation: { type: String, required: true },
        category: { type: String, required: true },
        source: { type: String, default: '' }
      }
    ]
  },
  {
    timestamps: true
  }
);

module.exports = mongoose.models.DailyQuiz || mongoose.model('DailyQuiz', dailyQuizSchema);
