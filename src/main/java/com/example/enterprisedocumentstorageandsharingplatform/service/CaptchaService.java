package com.example.enterprisedocumentstorageandsharingplatform.service;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Random;

@Service
public class CaptchaService {

    private static final String CAPTCHA_KEY = "LOGIN_CAPTCHA";
    private static final int WIDTH = 120;
    private static final int HEIGHT = 40;
    private static final int CODE_LENGTH = 4;

    public BufferedImage generateCaptcha(HttpSession session) {
        String code = generateCode();
        session.setAttribute(CAPTCHA_KEY, code);
        
        return createCaptchaImage(code);
    }

    public boolean validateCaptcha(HttpSession session, String userInput) {
        String sessionCode = (String) session.getAttribute(CAPTCHA_KEY);
        if (sessionCode == null || userInput == null) {
            return false;
        }
        session.removeAttribute(CAPTCHA_KEY);
        return sessionCode.equalsIgnoreCase(userInput.trim());
    }

    private String generateCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        Random random = new Random();
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(chars.charAt(random.nextInt(chars.length())));
        }
        return code.toString();
    }

    private BufferedImage createCaptchaImage(String code) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        Random random = new Random();

        // Background gradient
        GradientPaint bgPaint = new GradientPaint(0, 0, new Color(30, 30, 45), WIDTH, HEIGHT, new Color(45, 45, 65));
        g.setPaint(bgPaint);
        g.fillRect(0, 0, WIDTH, HEIGHT);

        // Add noise lines
        g.setStroke(new BasicStroke(1));
        for (int i = 0; i < 5; i++) {
            g.setColor(new Color(100, 100, 120, 50));
            int x1 = random.nextInt(WIDTH);
            int y1 = random.nextInt(HEIGHT);
            int x2 = random.nextInt(WIDTH);
            int y2 = random.nextInt(HEIGHT);
            g.drawLine(x1, y1, x2, y2);
        }

        // Draw code with distortion
        int x = 15;
        for (int i = 0; i < code.length(); i++) {
            g.setXORMode(new Color(0));
            
            int letterSize = 22 + random.nextInt(8);
            Font font = new Font("Arial", Font.BOLD | Font.ITALIC, letterSize);
            g.setFont(font);
            
            double angle = (random.nextDouble() - 0.5) * 0.4;
            g.rotate(angle, x + letterSize/2, HEIGHT/2);
            
            Color[] colors = {
                new Color(99, 102, 241),   // indigo
                new Color(139, 92, 246),   // purple
                new Color(168, 85, 247),   // violet
                new Color(217, 70, 239),   // fuchsia
            };
            g.setColor(colors[random.nextInt(colors.length)]);
            
            g.drawString(String.valueOf(code.charAt(i)), x, HEIGHT/2 + random.nextInt(6) - 3);
            
            g.rotate(-angle, x + letterSize/2, HEIGHT/2);
            x += 24;
        }

        // Add scattered dots
        for (int i = 0; i < 30; i++) {
            g.setColor(new Color(200, 200, 220, random.nextInt(100)));
            g.fillOval(random.nextInt(WIDTH), random.nextInt(HEIGHT), 2, 2);
        }

        g.dispose();
        return image;
    }
}
