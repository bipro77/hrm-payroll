package com.hrm.payroll.service.impl;

import com.hrm.payroll.entity.User;
import com.hrm.payroll.entity.UserPhoto;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.repository.UserPhotoRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.ProfilePhotoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class ProfilePhotoServiceImpl implements ProfilePhotoService {

    static final int SIZE = 256;
    private static final int MAX_SIDE = 6000;
    private static final long MAX_PIXELS = 24_000_000;
    private static final Set<String> FORMATS = Set.of("jpeg", "png");
    private static final String NOT_A_PICTURE = "Choose a JPEG or PNG picture";

    private final UserRepository userRepository;
    private final UserPhotoRepository photoRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<byte[]> find(String username) {
        return photoRepository.findById(idOf(username)).map(UserPhoto::getImage);
    }

    @Override
    public void save(String username, byte[] upload) {
        photoRepository.save(new UserPhoto(idOf(username), squareJpeg(upload), null));
    }

    @Override
    public void delete(String username) {
        photoRepository.findById(idOf(username)).ifPresent(photoRepository::delete);
    }

    private Long idOf(String username) {
        return userRepository.findByUsername(username)
                .map(User::getId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "username", username));
    }

    /**
     * Decodes the upload and draws it anew. What is stored is therefore always an image this
     * application wrote: hidden content and metadata such as the place a photo was taken are gone.
     */
    private static byte[] squareJpeg(byte[] upload) {
        BufferedImage source = decode(upload);
        int side = Math.min(source.getWidth(), source.getHeight());
        int x = (source.getWidth() - side) / 2;
        int y = (source.getHeight() - side) / 2;

        BufferedImage square = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = square.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            // JPEG has no transparency: without this, see-through areas would turn black.
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, SIZE, SIZE);
            graphics.drawImage(source, 0, 0, SIZE, SIZE, x, y, x + side, y + side, null);
        } finally {
            graphics.dispose();
        }

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(square, "jpeg", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode the picture", e);
        }
    }

    private static BufferedImage decode(byte[] upload) {
        try (ImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(upload))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new BadRequestException(NOT_A_PICTURE);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                if (!FORMATS.contains(reader.getFormatName().toLowerCase())) {
                    throw new BadRequestException(NOT_A_PICTURE);
                }
                // Asked before decoding: a tiny file can claim a size that would exhaust memory.
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width > MAX_SIDE || height > MAX_SIDE || (long) width * height > MAX_PIXELS) {
                    throw new BadRequestException("That picture is too large. Choose a smaller one.");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof BadRequestException refused) {
                throw refused;
            }
            // Damaged files make the decoders fail in various ways.
            throw new BadRequestException(NOT_A_PICTURE);
        }
    }
}
