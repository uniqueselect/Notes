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

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Exports rich Notes & Articles (feature image, category, tags, inline images, videos & attached files)
 * into:
 *  - .zip Rich Media Package (index.html + article.md + lossless media/* files/videos)
 *  - .html Standalone Web Document (embedded images, playable audio/video, downloadable files)
 *  - .pdf Multi-page A4 PDF Document (with embedded images + attachment appendix)
 *  - .md Markdown (with embedded images + file links)
 */
final class NoteDocumentExporter {
    private static final int PAGE_W = 595;
    private static final int PAGE_H = 842;
    private static final int MARGIN = 40;
    private static final int CONTENT_W = PAGE_W - MARGIN * 2;
    private static final int MAX_INLINE_HTML_MEDIA_BYTES = 20 * 1024 * 1024;

    private NoteDocumentExporter() { }

    static File exportNote(Context context, JSONObject note, String format, String fileName, File outDir) throws Exception {
        outDir.mkdirs();
        String safeBase = sanitize(fileName);
        if (safeBase.isEmpty()) {
            safeBase = sanitize(note.optString("title", "Note"));
            if (safeBase.isEmpty()) safeBase = "Note";
        }
        String fmt = format == null ? "pdf" : format.trim().toLowerCase(Locale.US);
        if ("zip".equals(fmt) || "bundle".equals(fmt)) {
            if (!safeBase.toLowerCase(Locale.US).endsWith(".zip")) safeBase += ".zip";
            File out = new File(outDir, safeBase);
            writeZipBundle(context, note, out);
            return out;
        }
        if ("html".equals(fmt)) {
            if (!safeBase.toLowerCase(Locale.US).endsWith(".html")) safeBase += ".html";
            File out = new File(outDir, safeBase);
            try (Writer w = new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8)) {
                w.write(buildHtmlDocument(context, note, null));
            }
            return out;
        }
        if ("md".equals(fmt)) {
            if (!safeBase.toLowerCase(Locale.US).endsWith(".md")) safeBase += ".md";
            File out = new File(outDir, safeBase);
            try (Writer w = new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8)) {
                w.write(buildMarkdown(context, note, null));
            }
            return out;
        }
        if (!safeBase.toLowerCase(Locale.US).endsWith(".pdf")) safeBase += ".pdf";
        File out = new File(outDir, safeBase);
        writePdf(context, note, out);
        return out;
    }

    private static void writeZipBundle(Context context, JSONObject note, File dest) throws Exception {
        Map<String, String> mediaRelById = new HashMap<>();
        Set<String> usedNames = new HashSet<>();
        List<MediaEntry> mediaEntries = new ArrayList<>();

        JSONObject feature = note.optJSONObject("featureImage");
        String featureRel = null;
        if (feature != null && !feature.optString("path", "").isEmpty()) {
            byte[] raw = readAssetBytes(context, feature);
            if (raw != null) {
                featureRel = "media/" + uniqueName(usedNames, sanitize(feature.optString("name", "cover.jpg")));
                mediaEntries.add(new MediaEntry(featureRel, raw));
            }
        }

        JSONArray assets = note.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.optJSONObject(i);
                if (a == null || a.optString("path", "").isEmpty()) continue;
                byte[] raw = readAssetBytes(context, a);
                if (raw == null) continue;
                String id = a.optString("id", "asset-" + i);
                String name = sanitize(a.optString("name", "attachment-" + i));
                if (name.isEmpty()) name = "attachment-" + i;
                String rel = "media/" + uniqueName(usedNames, name);
                mediaRelById.put(id, rel);
                mediaEntries.add(new MediaEntry(rel, raw));
            }
        }
        if (featureRel != null) mediaRelById.put("__feature__", featureRel);

        String html = buildHtmlDocument(context, note, mediaRelById);
        String md = buildMarkdown(context, note, mediaRelById);

        try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(dest)))) {
            writeZipText(zos, "index.html", html);
            writeZipText(zos, "article.md", md);
            for (MediaEntry me : mediaEntries) {
                zos.putNextEntry(new ZipEntry(me.relPath));
                zos.write(me.bytes);
                zos.closeEntry();
            }
        }
    }

    private static void writeZipText(ZipOutputStream zos, String name, String content) throws Exception {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static final class MediaEntry {
        final String relPath;
        final byte[] bytes;
        MediaEntry(String relPath, byte[] bytes) { this.relPath = relPath; this.bytes = bytes; }
    }

    private static String buildHtmlDocument(Context context, JSONObject note, Map<String, String> relById) {
        Map<String, JSONObject> assetsById = mapAssets(note.optJSONArray("assets"));
        String title = note.optString("title", "Untitled note");
        String category = note.optString("category", "").trim();
        String tags = note.optString("tags", "").trim();
        String dateLabel = note.optString("dateLabel", "");
        String assigned = note.optString("assignedLabel", "");

        StringBuilder sb = new StringBuilder();
        sb.append("<!doctype html><html><head><meta charset=\"utf-8\">");
        sb.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">");
        sb.append("<title>").append(escHtml(title)).append("</title>");
        sb.append("<style>");
        sb.append("body{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;max-width:760px;margin:28px auto;padding:0 18px;background:#0e131b;color:#e7edf5;line-height:1.65;}");
        sb.append("h1{margin:0 0 8px;font-size:26px;} .meta{color:#8fa2ba;font-size:13px;margin-bottom:18px;}");
        sb.append(".cover{width:100%;height:auto;border-radius:12px;margin:0 0 18px;display:block;}");
        sb.append("article img,article video{display:block;max-width:100%;height:auto;border-radius:10px;margin:10px auto;}");
        sb.append("article img[data-align='left'],article video[data-align='left']{margin-left:0;margin-right:auto;} article img[data-align='right'],article video[data-align='right']{margin-left:auto;margin-right:0;}");
        sb.append("article img[data-align='float-left'],article video[data-align='float-left']{float:left;margin:4px 14px 10px 0;} article img[data-align='float-right'],article video[data-align='float-right']{float:right;margin:4px 0 10px 14px;}");
        sb.append(".media-card{margin:14px 0;padding:12px;border:1px solid #2b384c;border-radius:10px;background:#151d28;clear:both;}");
        sb.append(".media-card video,.media-card audio{width:100%;max-height:420px;border-radius:8px;margin-top:8px;display:block;}");
        sb.append(".media-card a{color:#7bb3ff;font-weight:700;text-decoration:none;} blockquote{border-left:3px solid #4f8ef7;margin:12px 0;padding-left:12px;color:#b8c6d8;}");
        sb.append("</style></head><body>");
        sb.append("<h1>").append(escHtml(title)).append("</h1>");

        List<String> meta = new ArrayList<>();
        if (!assigned.isEmpty()) meta.add("No. " + escHtml(assigned));
        if (!category.isEmpty()) meta.add("Category: " + escHtml(category));
        if (!tags.isEmpty()) meta.add("Tags: " + escHtml(tags));
        if (!dateLabel.isEmpty()) meta.add(escHtml(dateLabel));
        if (!meta.isEmpty()) sb.append("<div class=\"meta\">").append(join(meta, " &bull; ")).append("</div>");

        JSONObject feature = note.optJSONObject("featureImage");
        if (feature != null && !feature.optString("path", "").isEmpty() && !note.optBoolean("featureAuto", false)) {
            String ref = relById != null ? relById.get("__feature__") : assetToDataUri(context, feature, MAX_INLINE_HTML_MEDIA_BYTES);
            if (ref != null) sb.append("<img class=\"cover\" src=\"").append(escHtml(ref)).append("\" alt=\"Cover\">");
        }

        String body = note.optString("content", "");
        Set<String> renderedInBody = new HashSet<>();
        Pattern assetPat = Pattern.compile("<(img|video|a)\\b[^>]*data-asset-id=[\"']([^\"']+)[\"'][^>]*>(?:.*?</\\1>)?", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        Matcher m = assetPat.matcher(body);
        StringBuffer outBody = new StringBuffer();
        while (m.find()) {
            String tagName = m.group(1).toLowerCase(Locale.US);
            String full = m.group();
            String id = m.group(2);
            JSONObject a = assetsById.get(id);
            String repl = "";
            if (a != null) {
                renderedInBody.add(id);
                String mime = a.optString("mimeType", "application/octet-stream").toLowerCase(Locale.US);
                String name = a.optString("name", "Attachment");
                String src = relById != null ? relById.get(id) : assetToDataUri(context, a, MAX_INLINE_HTML_MEDIA_BYTES);
                String align = attr(full, "data-align");
                String width = attr(full, "data-width");
                String height = attr(full, "data-height");
                String wStyle = "width:" + (width.isEmpty() ? "50" : width) + "%;";
                String hStyle = (!height.isEmpty() && !"0".equals(height)) ? ("height:" + height + "px;object-fit:contain;") : "height:auto;";
                if ("img".equals(tagName) && src != null) {
                    repl = "<img src=\"" + escHtml(src) + "\" alt=\"" + escHtml(name) + "\" style=\"" + wStyle + hStyle + "\" data-align=\"" + escHtml(align.isEmpty() ? "center" : align) + "\">";
                } else if ("video".equals(tagName) && src != null) {
                    repl = "<video controls playsinline src=\"" + escHtml(src) + "\" style=\"" + wStyle + hStyle + "\" data-align=\"" + escHtml(align.isEmpty() ? "center" : align) + "\"></video>";
                } else {
                    repl = buildHtmlMediaCard(name, mime, src, relById == null);
                }
            }
            m.appendReplacement(outBody, Matcher.quoteReplacement(repl));
        }
        m.appendTail(outBody);

        sb.append("<article>").append(outBody).append("</article>");

        // Append any attached assets not already referenced inline
        JSONArray allAssets = note.optJSONArray("assets");
        if (allAssets != null) {
            for (int i = 0; i < allAssets.length(); i++) {
                JSONObject a = allAssets.optJSONObject(i);
                if (a == null) continue;
                String id = a.optString("id", "");
                if (renderedInBody.contains(id)) continue;
                String mime = a.optString("mimeType", "application/octet-stream").toLowerCase(Locale.US);
                String name = a.optString("name", "Attachment");
                String src = relById != null ? relById.get(id) : assetToDataUri(context, a, MAX_INLINE_HTML_MEDIA_BYTES);
                sb.append(buildHtmlMediaCard(name, mime, src, relById == null));
            }
        }

        sb.append("</body></html>");
        return sb.toString();
    }

    private static String buildHtmlMediaCard(String name, String mime, String src, boolean standaloneHtml) {
        StringBuilder c = new StringBuilder("<div class=\"media-card\">");
        c.append("<div><strong>").append(escHtml(name)).append("</strong> <span style=\"color:#8fa2ba;font-size:12px\">(").append(escHtml(mime)).append(")</span></div>");
        if (src != null) {
            if (mime.startsWith("video/")) {
                c.append("<video controls src=\"").append(escHtml(src)).append("\"></video>");
            } else if (mime.startsWith("audio/")) {
                c.append("<audio controls src=\"").append(escHtml(src)).append("\"></audio>");
            } else if (mime.startsWith("image/")) {
                c.append("<img style=\"max-width:100%;height:auto;margin-top:8px;border-radius:8px\" src=\"").append(escHtml(src)).append("\" alt=\"").append(escHtml(name)).append("\">");
            }
            if (standaloneHtml) {
                c.append("<div style=\"margin-top:6px\"><a href=\"").append(escHtml(src)).append("\" download=\"").append(escHtml(name)).append("\">Download / Open ").append(escHtml(name)).append("</a></div>");
            } else {
                c.append("<div style=\"margin-top:6px\"><a href=\"").append(escHtml(src)).append("\">Open ").append(escHtml(name)).append("</a></div>");
            }
        } else {
            c.append("<div style=\"color:#f59e0b;font-size:12px;margin-top:4px\">Media too large for single HTML file — use Rich Package (.zip) export.</div>");
        }
        c.append("</div>");
        return c.toString();
    }

    private static String buildMarkdown(Context context, JSONObject note, Map<String, String> relById) {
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
            String ref = relById != null ? relById.get("__feature__") : assetToDataUri(context, feature, MAX_INLINE_HTML_MEDIA_BYTES);
            if (ref != null) {
                md.append("![").append(feature.optString("name", "Feature Image")).append("](").append(ref).append(")\n\n");
            }
        }

        String html = note.optString("content", "");
        String converted = htmlToMarkdown(context, html, assetsById, relById);
        md.append(converted).append("\n");

        JSONArray assets = note.optJSONArray("assets");
        if (assets != null) {
            List<String> extraFiles = new ArrayList<>();
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.optJSONObject(i);
                if (a == null) continue;
                if (!"image".equalsIgnoreCase(a.optString("kind", ""))) {
                    String id = a.optString("id", "");
                    String name = a.optString("name", "Attachment");
                    String ref = relById != null ? relById.get(id) : null;
                    extraFiles.add(ref != null ? ("- [" + name + "](" + ref + ")") : ("- " + name + " (" + a.optString("mimeType", "file") + ")"));
                }
            }
            if (!extraFiles.isEmpty()) {
                md.append("\n## Attachments\n").append(join(extraFiles, "\n")).append("\n");
            }
        }
        return md.toString();
    }

    private static String htmlToMarkdown(Context context, String html, Map<String, JSONObject> assets, Map<String, String> relById) {
        if (html == null) return "";
        String s = html;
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
                String ref = relById != null ? relById.get(id) : assetToDataUri(context, a, MAX_INLINE_HTML_MEDIA_BYTES);
                if (ref != null) {
                    repl = "\n\n![" + (alt.isEmpty() ? a.optString("name", "image") : alt) + "](" + ref + ")\n\n";
                }
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(repl));
        }
        m.appendTail(sb);
        s = sb.toString();

        Pattern linkPat = Pattern.compile("<a\\b[^>]*data-asset-id=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        Matcher lm = linkPat.matcher(s);
        StringBuffer lsb = new StringBuffer();
        while (lm.find()) {
            String id = lm.group(1), label = lm.group(2).replaceAll("<[^>]+>", "").trim();
            JSONObject a = assets.get(id);
            String ref = relById != null ? relById.get(id) : null;
            String repl = ref != null ? ("[" + (label.isEmpty() ? a.optString("name", "file") : label) + "](" + ref + ")") : ("[Attachment: " + label + "]");
            lm.appendReplacement(lsb, Matcher.quoteReplacement(repl));
        }
        lm.appendTail(lsb);
        s = lsb.toString();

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

        String title = note.optString("title", "Untitled note");
        cur.drawWrappedText(title, titlePaint, MARGIN, CONTENT_W, 24f);

        List<String> metas = new ArrayList<>();
        String assigned = note.optString("assignedLabel", "");
        String category = note.optString("category", "").trim();
        String tags = note.optString("tags", "").trim();
        String dateLabel = note.optString("dateLabel", "");
        if (!assigned.isEmpty()) metas.add("No. " + assigned);
        if (!category.isEmpty()) metas.add("Category: " + category);
        if (!tags.isEmpty()) metas.add("Tags: " + tags);
        if (!dateLabel.isEmpty()) metas.add(dateLabel);
        if (!metas.isEmpty()) cur.drawWrappedText(join(metas, "  |  "), metaPaint, MARGIN, CONTENT_W, 14f);
        cur.y += 8f;

        JSONObject feature = note.optJSONObject("featureImage");
        if (feature != null && !feature.optString("path", "").isEmpty() && !note.optBoolean("featureAuto", false)) {
            Bitmap bmp = decodeAssetBitmap(context, feature);
            if (bmp != null) {
                cur.drawBitmap(bmp, "full", 100, 0);
                bmp.recycle();
                cur.y += 10f;
            }
        }

        List<Block> blocks = parseHtmlBlocks(note.optString("content", ""));
        for (Block blk : blocks) {
            if (blk.isImage) {
                JSONObject asset = assetsById.get(blk.assetId);
                if (asset != null) {
                    Bitmap bmp = decodeAssetBitmap(context, asset);
                    if (bmp != null) {
                        cur.drawBitmap(bmp, blk.align, blk.widthPct, blk.heightPx);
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

        JSONArray allAssets = note.optJSONArray("assets");
        if (allAssets != null) {
            List<String> files = new ArrayList<>();
            for (int i = 0; i < allAssets.length(); i++) {
                JSONObject a = allAssets.optJSONObject(i);
                if (a != null && !"image".equalsIgnoreCase(a.optString("kind", ""))) {
                    files.add("- " + a.optString("name", "Attachment") + " (" + a.optString("mimeType", "file") + ")");
                }
            }
            if (!files.isEmpty()) {
                cur.y += 8f;
                cur.drawWrappedText("Attached Files & Media (use .zip / .html export to embed files & videos)", hPaint, MARGIN, CONTENT_W, 18f);
                for (String fl : files) cur.drawWrappedText(fl, metaPaint, MARGIN, CONTENT_W, 14f);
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
        int widthPct = 50;
        int heightPx = 0;
    }

    private static List<Block> parseHtmlBlocks(String html) {
        List<Block> out = new ArrayList<>();
        if (html == null) return out;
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
            try { imgBlk.widthPct = Math.max(15, Math.min(100, Integer.parseInt(attr(tag, "data-width")))); }
            catch (Exception e) { imgBlk.widthPct = 50; }
            try { imgBlk.heightPx = Math.max(0, Math.min(600, Integer.parseInt(attr(tag, "data-height")))); }
            catch (Exception e) { imgBlk.heightPx = 0; }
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

        PdfCanvasCursor(PdfDocument doc) { this.doc = doc; newPage(); }

        void newPage() {
            if (page != null) doc.finishPage(page);
            pageNum++;
            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create();
            page = doc.startPage(info);
            canvas = page.getCanvas();
            canvas.drawColor(Color.WHITE);
            y = MARGIN;
        }

        void ensureSpace(float h) { if (y + h > PAGE_H - MARGIN) newPage(); }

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

        void drawBitmap(Bitmap bmp, String align, int widthPct, int heightPx) {
            float targetW = CONTENT_W * (widthPct / 100f);
            float aspect = (float) bmp.getHeight() / Math.max(1, bmp.getWidth());
            float targetH = heightPx > 0 ? Math.min(PAGE_H - MARGIN * 2 - 20, heightPx * 0.75f) : (targetW * aspect);
            float maxH = PAGE_H - MARGIN * 2 - 20;
            if (targetH > maxH) {
                targetH = maxH;
                if (heightPx <= 0) targetW = targetH / Math.max(0.01f, aspect);
            }
            ensureSpace(targetH + 8f);
            float x = MARGIN;
            if ("center".equals(align)) x = MARGIN + (CONTENT_W - targetW) / 2f;
            else if ("right".equals(align) || "float-right".equals(align)) x = MARGIN + (CONTENT_W - targetW);
            RectF dst = new RectF(x, y, x + targetW, y + targetH);
            canvas.drawBitmap(bmp, null, dst, null);
            y += targetH + 8f;
        }

        void finish() {
            if (page != null) { doc.finishPage(page); page = null; }
        }
    }

    private static byte[] readAssetBytes(Context context, JSONObject asset) {
        try {
            File f = new File(asset.optString("path", "")).getCanonicalFile();
            File root = WebAttachmentStorage.attachmentDirectory(context).getCanonicalFile();
            if (!f.getPath().startsWith(root.getPath() + File.separator) || !f.isFile()) return null;
            return WebAttachmentStorage.readPlainBytes(context, f.getPath());
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Bitmap decodeAssetBitmap(Context context, JSONObject asset) {
        byte[] bytes = readAssetBytes(context, asset);
        if (bytes == null || bytes.length == 0) return null;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
    }

    private static String assetToDataUri(Context context, JSONObject asset, int maxBytes) {
        byte[] bytes = readAssetBytes(context, asset);
        if (bytes == null || bytes.length > maxBytes) return null;
        String mime = asset.optString("mimeType", "image/jpeg");
        return "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
    }

    private static String uniqueName(Set<String> used, String base) {
        String candidate = base;
        int idx = 2;
        int dot = base.lastIndexOf('.');
        String stem = dot > 0 ? base.substring(0, dot) : base;
        String ext = dot > 0 ? base.substring(dot) : "";
        while (used.contains(candidate.toLowerCase(Locale.US))) {
            candidate = stem + "-" + idx + ext;
            idx++;
        }
        used.add(candidate.toLowerCase(Locale.US));
        return candidate;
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

    private static String escHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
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
