const express = require('express');
const router = express.Router();
const quizController = require('../controllers/quizController');
const { protect } = require('../middleware/authMiddleware');

router.post('/submit', protect, quizController.submitQuiz);
router.get('/history', protect, quizController.getQuizHistory);

router.get('/daily/status', protect, quizController.getDailyQuizStatus);
router.post('/daily/start', protect, quizController.startDailyQuiz);
router.post('/daily/save-progress', protect, quizController.saveDailyQuizProgress);
router.post('/daily/submit', protect, quizController.submitDailyQuiz);
router.get('/daily/result/:dateStr', protect, quizController.getDailyQuizResult);

module.exports = router;
