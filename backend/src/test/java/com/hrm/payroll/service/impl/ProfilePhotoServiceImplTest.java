package com.hrm.payroll.service.impl;

import com.hrm.payroll.entity.User;
import com.hrm.payroll.entity.UserPhoto;
import com.hrm.payroll.exception.BadRequestException;
import com.hrm.payroll.repository.UserPhotoRepository;
import com.hrm.payroll.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProfilePhotoServiceImplTest {

    private final UserRepository users = mock(UserRepository.class);
    private final UserPhotoRepository photos = mock(UserPhotoRepository.class);
    private final ProfilePhotoServiceImpl service = new ProfilePhotoServiceImpl(users, photos);

    @BeforeEach
    void setUp() {
        when(users.findByUsername("arif")).thenReturn(Optional.of(User.builder().id(4L).username("arif").build()));
    }

    private static byte[] picture(String format, int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // A new ARGB image is fully see-through, which JPEG cannot hold.
        int type = format.equals("png") ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        ImageIO.write(new BufferedImage(width, height, type), format, out);
        return out.toByteArray();
    }

    private BufferedImage saved() throws IOException {
        ArgumentCaptor<UserPhoto> captor = ArgumentCaptor.forClass(UserPhoto.class);
        verify(photos).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(4L);
        return ImageIO.read(new ByteArrayInputStream(captor.getValue().getImage()));
    }

    @Test
    void storesASmallSquareJpegWithWhiteWhereItWasSeeThrough() throws IOException {
        service.save("arif", picture("png", 900, 400));

        BufferedImage image = saved();
        assertThat(image.getWidth()).isEqualTo(256);
        assertThat(image.getHeight()).isEqualTo(256);
        assertThat(new Color(image.getRGB(128, 128)).getRed()).isGreaterThan(250);
    }

    @Test
    void acceptsAJpeg() throws IOException {
        service.save("arif", picture("jpeg", 100, 300));

        assertThat(saved().getWidth()).isEqualTo(256);
    }

    @Test
    void refusesAnotherImageFormat() throws IOException {
        byte[] gif = picture("gif", 50, 50);

        assertThatThrownBy(() -> service.save("arif", gif)).isInstanceOf(BadRequestException.class);
        verify(photos, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "<svg onload=alert(1)>", "\u0089PNG broken"})
    void refusesWhatIsNotAPicture(String content) {
        assertThatThrownBy(() -> service.save("arif", content.getBytes(StandardCharsets.ISO_8859_1)))
                .isInstanceOf(BadRequestException.class);
        verify(photos, never()).save(any());
    }

    @Test
    void refusesHugeDimensionsBeforeDecoding() throws IOException {
        byte[] wide = picture("png", 7000, 2);

        assertThatThrownBy(() -> service.save("arif", wide))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("too large");
    }

    @Test
    void removesOnlyTheCallersPicture() {
        UserPhoto mine = new UserPhoto(4L, new byte[]{1}, null);
        when(photos.findById(4L)).thenReturn(Optional.of(mine));

        service.delete("arif");

        verify(photos).delete(mine);
    }
}
