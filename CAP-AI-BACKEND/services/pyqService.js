
const axios = require('axios');
const fs = require('fs');
const path = require('path');
const os = require('os');
const unzipper = require('unzipper');
const { pipeline } = require('stream/promises');

const PYQ_ZIP_URL =
    process.env.PYQ_ZIP_URL ||
    'https://github.com/sonalpatani0105/CAP-AI/releases/download/pyq-v1/pyq.zip';

const PYQ_DIR = path.join(__dirname, '..', 'pyq');
const MAX_ZIP_SIZE = 500 * 1024 * 1024;
const MAX_EXTRACTED_SIZE = 500 * 1024 * 1024;

async function downloadAndExtractPyq() {
    const tempZip = path.join(os.tmpdir(), `cap-ai-pyq-${process.pid}.zip`);
    const stagingDir = path.join(__dirname, '..', `.pyq-staging-${process.pid}`);
    const backupDir = path.join(__dirname, '..', `.pyq-backup-${process.pid}`);

    try {
        console.log('[PYQ] Downloading PYQ archive...');

        const response = await axios.get(PYQ_ZIP_URL, {
            responseType: 'stream',
            timeout: 180000,
            maxRedirects: 5
        });

        const contentLength = Number(response.headers['content-length'] || 0);

        if (contentLength > MAX_ZIP_SIZE) {
            response.data.destroy();
            throw new Error('PYQ ZIP exceeds the allowed download size.');
        }

        await pipeline(response.data, fs.createWriteStream(tempZip));

        console.log('[PYQ] Download complete. Extracting PDFs...');

        await fs.promises.rm(stagingDir, { recursive: true, force: true });
        await fs.promises.mkdir(stagingDir, { recursive: true });

        const archive = await unzipper.Open.file(tempZip);

        if (archive.files.length > 1000) {
            throw new Error('PYQ archive contains too many entries.');
        }

        let extractedSize = 0;
        let pdfCount = 0;

        for (const entry of archive.files) {
            const entryPath = entry.path.replace(/\\/g, '/');

            if (
                entryPath.startsWith('/') ||
                entryPath.split('/').includes('..') ||
                !entryPath.startsWith('pyq/')
            ) {
                throw new Error(`Unsafe path in PYQ archive: ${entryPath}`);
            }

            const relativePath = entryPath.substring(4);

            if (!relativePath) continue;

            const destination = path.resolve(stagingDir, relativePath);

            if (!destination.startsWith(stagingDir + path.sep)) {
                throw new Error('Unsafe extraction path detected.');
            }

            if (entry.type === 'Directory') {
                await fs.promises.mkdir(destination, { recursive: true });
                continue;
            }

            if (!entryPath.toLowerCase().endsWith('.pdf')) {
                entry.stream().resume();
                continue;
            }

            extractedSize += entry.uncompressedSize || 0;

            if (extractedSize > MAX_EXTRACTED_SIZE) {
                throw new Error('Extracted PYQ files exceed the allowed size.');
            }

            await fs.promises.mkdir(path.dirname(destination), {
                recursive: true
            });

            await pipeline(
                entry.stream(),
                fs.createWriteStream(destination, { flags: 'wx' })
            );

            pdfCount++;
        }

        if (pdfCount === 0) {
            throw new Error('No PDF files found in the PYQ archive.');
        }

        console.log(`[PYQ] Extracted ${pdfCount} PDF files.`);

        const hadOldFolder = fs.existsSync(PYQ_DIR);

        if (hadOldFolder) {
            await fs.promises.rename(PYQ_DIR, backupDir);
        }

        try {
            await fs.promises.rename(stagingDir, PYQ_DIR);
        } catch (error) {
            if (hadOldFolder) {
                await fs.promises.rename(backupDir, PYQ_DIR);
            }
            throw error;
        }

        await fs.promises.rm(backupDir, { recursive: true, force: true });

        console.log('[PYQ] PYQ files are ready.');

        return { success: true, pdfCount };

    } catch (error) {
        console.error('[PYQ] Setup failed:', error.message);
        throw error;

    } finally {
        await fs.promises.rm(tempZip, { force: true });
        await fs.promises.rm(stagingDir, { recursive: true, force: true });
    }
}

module.exports = { downloadAndExtractPyq };
