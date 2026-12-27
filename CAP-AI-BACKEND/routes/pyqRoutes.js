const express = require('express');
const router = express.Router();
const pyqController = require('../controllers/pyqController');
const { protect } = require('../middleware/authMiddleware');

// Get list of PYQs for a category
router.get('/:category', protect, pyqController.getPyqList);

// Download/View a specific PYQ PDF
router.get('/:category/download/:filename', protect, pyqController.downloadPyq);

module.exports = router;
