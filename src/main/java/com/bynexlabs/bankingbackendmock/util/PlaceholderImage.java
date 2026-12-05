package com.bynexlabs.bankingbackendmock.util;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * A drawn stand-in for a KYC document image (ID-card proportions), returned for seeded members
 * who never had a real file uploaded. Spring Boot runs headless, so no display is needed.
 */
public final class PlaceholderImage {

    private static final int WIDTH = 540;
    private static final int HEIGHT = 340;
    private static final int PADDING = 30;
    private static final int TITLE_SIZE = 22;
    private static final int LINE_SIZE = 18;
    private static final int LINE_GAP = 34;
    private static final Color CARD_COLOUR = new Color(0xEE, 0xF2, 0xFF);
    private static final Color TEXT_COLOUR = new Color(0x31, 0x2E, 0x81);

    private PlaceholderImage() {
    }

    public static byte[] idCardPng(String fullName, String documentType, String idNumber) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setColor(CARD_COLOUR);
            graphics.fillRect(0, 0, WIDTH, HEIGHT);
            graphics.setColor(TEXT_COLOUR);
            graphics.drawRect(PADDING / 2, PADDING / 2, WIDTH - PADDING, HEIGHT - PADDING);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, TITLE_SIZE));
            graphics.drawString("MOCK ID DOCUMENT", PADDING, PADDING * 2);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, LINE_SIZE));
            int y = PADDING * 2 + LINE_GAP * 2;
            graphics.drawString("Name: " + fullName, PADDING, y);
            graphics.drawString("Type: " + documentType, PADDING, y + LINE_GAP);
            graphics.drawString("Number: " + idNumber, PADDING, y + LINE_GAP * 2);
            graphics.drawString("Test data, not a real document", PADDING, y + LINE_GAP * 4);
        } finally {
            graphics.dispose();
        }
        return toPng(image);
    }

    private static byte[] toPng(BufferedImage image) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not draw the placeholder KYC image", e);
        }
    }
}
