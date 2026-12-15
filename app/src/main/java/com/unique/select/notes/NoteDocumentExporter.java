package com.unique.select.notes;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Exports rich article-style Notes (feature image, category, tags, inline positioned/resized images)
 * into standalone .md (with embedded images) or multi-page A4 .pdf (API 19+ android.graphics.pdf.PdfDocument).
 */
final class NoteDocumentExporter {
    private static final int PAGE_W = 595;
    private static final int PAGE_H = 842;
    private static final int MARGIN = 40;
    private static final int CONTENT_W = PAGE_W - MARGIN * 2;

    private NoteDocumentExporter() { }

    static File exportNote(Context context, JSONObject note, String format, String fileName, File outDir) throws Exception {
        outDir.mkdirs();
        String safeBase = sanitize(fileName);
        if (safeBase.isEmpty()) {
            safeBase = sanitize(note.optString("title", "Note"));
            if (safeBase.isEmpty()) safeBase = "Note";
        }
        if ("md".equalsIgnoreCase(format)) {
            if (!safeBase.toLowerCase().endsWith(".md")) safeBase += ".md";
            File out = new File(outDir, safeBase);
            writeMarkdown(context, note, out);
            return out;
        }
        if (!safeBase.toLowerCase().endsWith(".pdf")) safeBase += ".pdf";
        File out = new File(outDir, safeBase);
        writePdf(context, note, out);
        return out;
    }

    private static void writeMarkdown(Context context, JSONObject note, File dest) throws Exception {
        Map<String, JSONObject> assetsById = mapAssets(note.optJSONArray("assets"));
        String title = note.optString("title", "Untitled note");
        String category = note.optString("category", "").trim();
        String tags = note.optString("tags", "").trim();
        String dateLabel = note.optString("dateLabel", "");
        String assigned = note.optString("assignedLabel", "");

        StringBuilder md = new StringBuilder();
        md.append("# ").append(title).append("\n\n");
        if (!category.isEmpty() || !tags.isEmpty() || !dateLabel.isEmpty() || !assigned.isEmpty()) {
            if (!assigned.isEmpty()) md.append("- **No.:** ").append(assigned).append("\n");
            if (!category.isEmpty()) md.append("- **Category:** ").append(category).append("\n");
            if (!tags.isEmpty()) md.append("- **Tags:** ").append(tags).append("\n");
            if (!dateLabel.isEmpty()) md.append("- **Created:** ").append(dateLabel).append("\n");
            md.append("\n");
        }

        JSONObject feature = note.optJSONObject("featureImage");
        if (feature != null && !feature.optString("path", "").isEmpty()) {
            String dataUri = assetToDataUri(context, feature);
            if (dataUri != null) {
                md.append("![").append(feature.optString("name", "Feature Image")).append("](").append(dataUri).append(")\n\n");
            }
        }

        String html = note.optString("content", "");
        String converted = htmlToMarkdown(context, html, assetsById);
        md.append(converted).append("\n");

        try (Writer w = new OutputStreamWriter(new FileOutputStream(dest), StandardCharsets.UTF_8)) {
            w.write(md.toString());
        }
    }

    private static String htmlToMarkdown(Context context, String html, Map<String, JSONObject> assets) {
        if (html == null) return "";
        String s = html;
        // Replace <img ... data-asset-id="..."> with embedded data URI markdown images
        Pattern imgPat = Pattern.compile("<img\\b[^>]*>", Pattern.CASE_INSENSITIVE);
        Matcher m = imgPat.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String tag = m.group();
            String id = attr(tag, "data-asset-id");
            String alt = attr(tag, "alt");
            JSONObject a = assets.get(id);
            String repl = "";
            if (a != null) {
                String dataUri = assetToDataUri(context, a);
                if (dataUri != null) {
                    repl = "\n\n![" + (alt.isEmpty() ? a.optString("name", "image") : alt) + "](" + dataUri + ")\n\n";
                }
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(repl));
        }
        m.appendTail(sb);
        s = sb.toString();

        s = s.replaceAll("(?i)<h1[^>]*>(.*?)</h1>", "\n# $1\n\n");
        s = s.replaceAll("(?i)<h2[^>]*>(.*?)</h2>", "\n## $1\n\n");
        s = s.replaceAll("(?i)<h3[^>]*>(.*?)</h3>", "\n### $1\n\n");
        s = s.replaceAll("(?i)<blockquote[^>]*>(.*?)</blockquote>", "\n> $1\n\n");
        s = s.replaceAll("(?i)<(b|strong)[^>]*>(.*?)</\\1>", "**$2**");
        s = s.replaceAll("(?i)<(i|em)[^>]*>(.*?)</\\1>", "*$2*");
        s = s.replaceAll("(?i)<(s|strike)[^>]*>(.*?)</\\1>", "~~$2~~");
        s = s.replaceAll("(?i)<li[^>]*>(.*?)</li>", "- $1\n");
        s = s.replaceAll("(?i)<br\\s*/?>", "\n");
        s = s.replaceAll("(?i)</p>", "\n\n");
        s = s.replaceAll("(?i)<p[^>]*>", "");
        s = s.replaceAll("(?i)</div>", "\n");
        s = s.replaceAll("(?i)<div[^>]*>", "");
        s = s.replaceAll("(?i)<a\\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", "[$2]($1)");
        s = s.replaceAll("<[^>]+>", "");
        s = unescape(s);
        return s.replaceAll("\n{3,}", "\n\n").trim();
    }

    private static void writePdf(Context context, JSONObject note, File dest) throws Exception {
        Map<String, JSONObject> assetsById = mapAssets(note.optJSONArray("assets"));
        PdfDocument doc = new PdfDocument();
        PdfCanvasCursor cur = new PdfCanvasCursor(doc);

        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.rgb(17, 24, 39));
        titlePaint.setTextSize(19f);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        Paint metaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        metaPaint.setColor(Color.rgb(79, 102, 132));
        metaPaint.setTextSize(9.5f);

        Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(Color.rgb(31, 41, 55));
        bodyPaint.setTextSize(11.5f);

        Paint hPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        hPaint.setColor(Color.rgb(17, 24, 39));
        hPaint.setTextSize(14.5f);
        hPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        Paint quotePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        quotePaint.setColor(Color.rgb(71, 85, 105));
        quotePaint.setTextSize(11f);
        quotePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.ITALIC));

        // Title
        String title = note.optString("title", "Untitled note");
        cur.drawWrappedText(title, titlePaint, MARGIN, CONTENT_W, 24f);

        // Metadata line
        List<String> metas = new ArrayList<>();
        String assigned = note.optString("assignedLabel", "");
        String category = note.optString("category", "").trim();
        String tags = note.optString("tags", "").trim();
        String dateLabel = note.optString("dateLabel", "");
        if (!assigned.isEmpty()) metas.add("No. " + assigned);
        if (!category.isEmpty()) metas.add("Category: " + category);
        if (!tags.isEmpty()) metas.add("Tags: " + tags);
        if (!dateLabel.isEmpty()) metas.add(dateLabel);
        if (!metas.isEmpty()) {
            cur.drawWrappedText(join(metas, "  |  "), metaPaint, MARGIN, CONTENT_W, 14f);
        }
        cur.y += 8f;

        // Feature Image
        JSONObject feature = note.optJSONObject("featureImage");
        if (feature != null && !feature.optString("path", "").isEmpty()) {
            Bitmap bmp = decodeAssetBitmap(context, feature);
            if (bmp != null) {
                cur.drawBitmap(bmp, "full", 100);
                bmp.recycle();
                cur.y += 10f;
            }
        }

        // Parse HTML blocks in order (text blocks & inline images)
        List<Block> blocks = parseHtmlBlocks(note.optString("content", ""));
        for (Block blk : blocks) {
            if (blk.isImage) {
                JSONObject asset = assetsById.get(blk.assetId);
                if (asset != null) {
                    Bitmap bmp = decodeAssetBitmap(context, asset);
                    if (bmp != null) {
                        cur.drawBitmap(bmp, blk.align, blk.widthPct);
                        bmp.recycle();
                    }
                }
            } else if (!blk.text.trim().isEmpty()) {
                if ("H".equals(blk.kind)) {
                    cur.y += 4f;
                    cur.drawWrappedText(blk.text, hPaint, MARGIN, CONTENT_W, 18f);
                } else if ("Q".equals(blk.kind)) {
                    cur.drawWrappedText("| " + blk.text, quotePaint, MARGIN + 10, CONTENT_W - 10, 15f);
                } else {
                    cur.drawWrappedText(blk.text, bodyPaint, MARGIN, CONTENT_W, 16f);
                }
                cur.y += 4f;
            }
        }

        cur.finish();
        try (FileOutputStream fos = new FileOutputStream(dest)) {
            doc.writeTo(fos);
        } finally {
            doc.close();
        }
    }

    private static final class Block {
        boolean isImage;
        String kind = "P";
        String text = "";
        String assetId = "";
        String align = "center";
        int widthPct = 100;
    }

    private static List<Block> parseHtmlBlocks(String html) {
        List<Block> out = new ArrayList<>();
        if (html == null) return out;
        // Split around <img ...> tags first so inline images appear at exact article positions
        Pattern imgPat = Pattern.compile("<img\\b[^>]*>", Pattern.CASE_INSENSITIVE);
        Matcher m = imgPat.matcher(html);
        int last = 0;
        while (m.find()) {
            String before = html.substring(last, m.start());
            appendTextBlocks(out, before);
            String tag = m.group();
            Block imgBlk = new Block();
            imgBlk.isImage = true;
            imgBlk.assetId = attr(tag, "data-asset-id");
            imgBlk.align = attr(tag, "data-align");
            if (imgBlk.align.isEmpty()) imgBlk.align = "center";
            try { imgBlk.widthPct = Math.max(25, Math.min(100, Integer.parseInt(attr(tag, "data-width")))); }
            catch (Exception e) { imgBlk.widthPct = 100; }
            out.add(imgBlk);
            last = m.end();
        }
        appendTextBlocks(out, html.substring(last));
        return out;
    }

    private static void appendTextBlocks(List<Block> out, String fragment) {
        if (fragment == null || fragment.trim().isEmpty()) return;
        String marked = fragment
                .replaceAll("(?i)<h[1-3][^>]*>", "\n@@H@@")
                .replaceAll("(?i)<blockquote[^>]*>", "\n@@Q@@")
                .replaceAll("(?i)<li[^>]*>", "\n• ")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</(p|div|h1|h2|h3|blockquote|li)>", "\n")
                .replaceAll("<[^>]+>", "");
        marked = unescape(marked);
        String[] lines = marked.split("\n");
        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            Block b = new Block();
            if (t.startsWith("@@H@@")) { b.kind = "H"; b.text = t.substring(5).trim(); }
            else if (t.startsWith("@@Q@@")) { b.kind = "Q"; b.text = t.substring(5).trim(); }
            else { b.kind = "P"; b.text = t; }
            out.add(b);
        }
    }

    private static final class PdfCanvasCursor {
        final PdfDocument doc;
        PdfDocument.Page page;
        Canvas canvas;
        int pageNum = 0;
        float y = MARGIN;

        PdfCanvasCursor(PdfDocument doc) {
            this.doc = doc;
            newPage();
        }

        void newPage() {
            if (page != null) doc.finishPage(page);
            pageNum++;
            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create();
            page = doc.startPage(info);
            canvas = page.getCanvas();
            canvas.drawColor(Color.WHITE);
            y = MARGIN;
        }

        void ensureSpace(float h) {
            if (y + h > PAGE_H - MARGIN) newPage();
        }

        void drawWrappedText(String text, Paint paint, float x, float maxW, float lineH) {
            String[] words = text.split("\\s+");
            StringBuilder line = new StringBuilder();
            for (String w : words) {
                String test = line.length() == 0 ? w : (line + " " + w);
                if (paint.measureText(test) > maxW && line.length() > 0) {
                    ensureSpace(lineH);
                    canvas.drawText(line.toString(), x, y + lineH * 0.78f, paint);
                    y += lineH;
                    line = new StringBuilder(w);
                } else {
                    line = new StringBuilder(test);
                }
            }
            if (line.length() > 0) {
                ensureSpace(lineH);
                canvas.drawText(line.toString(), x, y + lineH * 0.78f, paint);
                y += lineH;
            }
        }

        void drawBitmap(Bitmap bmp, String align, int widthPct) {
            float targetW = CONTENT_W * (widthPct / 100f);
            float aspect = (float) bmp.getHeight() / Math.max(1, bmp.getWidth());
            float targetH = targetW * aspect;
            float maxH = PAGE_H - MARGIN * 2 - 20;
            if (targetH > maxH) {
                targetH = maxH;
                targetW = targetH / Math.max(0.01f, aspect);
            }
            ensureSpace(targetH + 8f);
            float x = MARGIN;
            if ("center".equals(align)) x = MARGIN + (CONTENT_W - targetW) / 2f;
            else if ("right".equals(align)) x = MARGIN + (CONTENT_W - targetW);
            RectF dst = new RectF(x, y, x + targetW, y + targetH);
            canvas.drawBitmap(bmp, null, dst, null);
            y += targetH + 8f;
        }

        void finish() {
            if (page != null) {
                doc.finishPage(page);
                page = null;
            }
        }
    }

    private static Bitmap decodeAssetBitmap(Context context, JSONObject asset) {
        try {
            File f = new File(asset.optString("path", "")).getCanonicalFile();
            File root = WebAttachmentStorage.attachmentDirectory(context).getCanonicalFile();
            if (!f.getPath().startsWith(root.getPath() + File.separator) || !f.isFile()) return null;
            byte[] bytes = WebAttachmentStorage.readPlainBytes(context, f.getPath());
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String assetToDataUri(Context context, JSONObject asset) {
        try {
            File f = new File(asset.optString("path", "")).getCanonicalFile();
            File root = WebAttachmentStorage.attachmentDirectory(context).getCanonicalFile();
            if (!f.getPath().startsWith(root.getPath() + File.separator) || !f.isFile()) return null;
            byte[] bytes = WebAttachmentStorage.readPlainBytes(context, f.getPath());
            String mime = asset.optString("mimeType", "image/jpeg");
            return "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Map<String, JSONObject> mapAssets(JSONArray arr) {
        Map<String, JSONObject> map = new HashMap<>();
        if (arr == null) return map;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && !o.optString("id", "").isEmpty()) map.put(o.optString("id"), o);
        }
        return map;
    }

    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile(name + "\\s*=\\s*[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE).matcher(tag);
        return m.find() ? m.group(1) : "";
    }

    private static String unescape(String s) {
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ");
    }

    private static String sanitize(String s) {
        return s == null ? "" : s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "_").trim();
    }

    private static String join(List<String> items, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(items.get(i));
        }
        return sb.toString();
    }
}
