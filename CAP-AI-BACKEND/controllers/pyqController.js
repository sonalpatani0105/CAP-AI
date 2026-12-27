const path = require('path');
const fs = require('fs');

const validCategories = ['upsc', 'ssc', 'ibps', 'sbi', 'rrb'];
const pyqBasePath = path.join(__dirname, '..', 'pyq');

// Get list of PDFs for a category
exports.getPyqList = (req, res) => {
    const category = req.params.category?.toLowerCase();

    if (!validCategories.includes(category)) {
        return res.status(400).json({ success: false, message: 'Invalid category' });
    }

    const categoryPath = path.join(pyqBasePath, category);

    if (!fs.existsSync(categoryPath)) {
        return res.status(200).json({ success: true, data: [] });
    }

    fs.readdir(categoryPath, (err, files) => {
        if (err) {
            console.error('Error reading directory:', err);
            return res.status(500).json({ success: false, message: 'Failed to read directory' });
        }

        // Filter only PDFs
        const pdfFiles = files.filter(f => f.toLowerCase().endsWith('.pdf'));

        const list = pdfFiles.map(file => {
            // Try to extract year from filename
            const yearMatch = file.match(/20\d{2}/);
            const year = yearMatch ? yearMatch[0] : null;

            return {
                fileName: file,
                title: file.replace('.pdf', '').replace(/[-_]/g, ' '),
                category: category.toUpperCase(),
                year: year
            };
        });

        res.status(200).json({ success: true, data: list });
    });
};

// Serve a specific PDF file
exports.downloadPyq = (req, res) => {
    const category = req.params.category?.toLowerCase();
    const filename = req.params.filename;

    if (!validCategories.includes(category)) {
        return res.status(400).json({ success: false, message: 'Invalid category' });
    }

    // Prevent directory traversal
    if (!filename || filename.includes('..') || filename.includes('/') || filename.includes('\\')) {
        return res.status(403).json({ success: false, message: 'Invalid filename' });
    }

    const filePath = path.join(pyqBasePath, category, filename);

    if (!fs.existsSync(filePath)) {
        return res.status(404).json({ success: false, message: 'File not found' });
    }

    res.sendFile(filePath);
};
