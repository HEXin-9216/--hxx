package com.example.enterprisedocumentstorageandsharingplatform.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * 水印服务（PDFBox 3.0.3 兼容）
 */
@Service
@Slf4j
public class WatermarkService {

    private static final float ALPHA = 0.75f;
    private static final int FONT_SIZE = 30;
    private static final int SPACING_X = 240;
    private static final int SPACING_Y = 150;
    private static final int ANGLE = -30;

    private final PDType1Font helveticaBold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

    /**
     * 在图片上叠水印，返回新的字节流（PNG）
     */
    public byte[] overlayImage(byte[] imageBytes, String text) throws IOException {
        if (imageBytes == null || imageBytes.length == 0) return imageBytes;
        if (text == null || text.isEmpty()) return imageBytes;

        BufferedImage src;
        try (InputStream in = new ByteArrayInputStream(imageBytes)) {
            src = ImageIO.read(in);
        }
        if (src == null) {
            log.warn("[Watermark] Cannot read image, return original bytes");
            return imageBytes;
        }

        int w = src.getWidth();
        int h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        try {
            g.drawImage(src, 0, 0, null);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(new Font("Microsoft YaHei", Font.BOLD, FONT_SIZE));

            double theta = Math.toRadians(ANGLE);
            FontRenderContext frc = g.getFontRenderContext();
            LineMetrics metrics = g.getFont().getLineMetrics(text, frc);
            int textW = (int) Math.ceil(g.getFont().getStringBounds(text, frc).getWidth()) + 18;
            int textH = (int) Math.ceil(metrics.getHeight()) + 12;
            for (int y = -h; y < h * 2; y += SPACING_Y) {
                for (int x = -w; x < w * 2; x += SPACING_X) {
                    int tx = x;
                    int ty = y;
                    g.rotate(theta, tx, ty);
                    g.setColor(new Color(200, 230, 255, 120));
                    g.fillRect(tx - 4, ty - textH + 4, textW, textH);
                    g.setColor(new Color(70, 145, 255, 220));
                    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, ALPHA));
                    g.drawString(text, tx, ty);
                    g.rotate(-theta, tx, ty);
                }
            }
        } finally {
            g.dispose();
        }

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(out, "png", baos);
        return baos.toByteArray();
    }

    /**
     * 在 PDF 上叠水印（每页斜向重复铺满）
     */
    public byte[] overlayPdf(byte[] pdfBytes, String text) {
        if (pdfBytes == null || pdfBytes.length == 0) return pdfBytes;
        if (text == null || text.isEmpty()) return pdfBytes;

        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
            gs.setNonStrokingAlphaConstant(ALPHA);
            gs.setStrokingAlphaConstant(ALPHA);

            for (PDPage page : doc.getPages()) {
                PDRectangle box = page.getMediaBox();
                float pageW = box.getWidth();
                float pageH = box.getHeight();

                try (PDPageContentStream cs = new PDPageContentStream(
                        doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    cs.saveGraphicsState();
                    cs.setGraphicsStateParameters(gs);
                    cs.setFont(helveticaBold, FONT_SIZE);
                    cs.setNonStrokingColor(0.65f, 0.85f, 1.0f);

                    double theta = Math.toRadians(ANGLE);
                    float cos = (float) Math.cos(theta);
                    float sin = (float) Math.sin(theta);

                    for (int y = 0; y < pageH; y += SPACING_Y) {
                        for (int x = 0; x < pageW; x += SPACING_X) {
                            cs.beginText();
                            cs.setTextMatrix(new Matrix(cos, sin, -sin, cos, x, y));
                            cs.showText(text);
                            cs.endText();
                        }
                    }
                    cs.restoreGraphicsState();
                }
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            doc.save(baos);
            return baos.toByteArray();
        } catch (Exception e) {
            log.error("[Watermark] PDF watermark failed, fallback to original", e);
            return pdfBytes;
        }
    }
}
