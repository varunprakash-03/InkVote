package com.varun.voting.service;

import com.varun.voting.exception.ApiException;
import com.varun.voting.model.StoredImage;
import com.varun.voting.repository.StoredImageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.UUID;

/**
 * Stores public pictures. Every upload is decoded and written again, so only pixels are kept: hidden data
 * such as the GPS position in a phone photo, or a script inside a fake image, does not survive.
 */
@Service
@RequiredArgsConstructor
public class ImageService {

    private static final int MAX_SIDE = 1000;
    private static final long MAX_PIXELS = 25_000_000;

    private final StoredImageRepository imageRepository;

    public UUID store(byte[] upload) {
        BufferedImage image = shrink(decode(upload));
        boolean transparent = image.getColorModel().hasAlpha();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, transparent ? "png" : "jpg", out);
        } catch (IOException e) {
            throw unreadable();
        }
        return imageRepository.save(new StoredImage(transparent ? "image/png" : "image/jpeg", out.toByteArray()))
                .getId();
    }

    public StoredImage find(UUID id) {
        return imageRepository.findById(id).orElseThrow(() -> ApiException.notFound("Image not found"));
    }

    /** The id is optional, but when given it must point to an uploaded image. */
    void requireExists(UUID id) {
        if (id != null && !imageRepository.existsById(id)) {
            throw ApiException.notFound("Image not found. Upload it again.");
        }
    }

    private static BufferedImage decode(byte[] upload) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(upload))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw unreadable();
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase();
                if (!format.equals("jpeg") && !format.equals("png")) {
                    throw unreadable();
                }
                reader.setInput(input);
                // Read the size first: a tiny file can expand to gigabytes of pixels.
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "The image has too many pixels");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw unreadable();
        }
    }

    private static BufferedImage shrink(BufferedImage source) {
        double scale = Math.min(1, (double) MAX_SIDE / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage result = new BufferedImage(width, height,
                source.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        return result;
    }

    private static ApiException unreadable() {
        return new ApiException(HttpStatus.BAD_REQUEST, "Upload a JPEG or PNG image");
    }
}
