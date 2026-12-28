package kz.mezun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

class PhotoTest extends FlowTest {

  @Autowired private S3Client s3;

  private TestSchool school;
  private TestUser owner;
  private Cookie session;

  @BeforeEach
  void setUp() throws Exception {
    school = school(organization());
    owner = member(school.gen2024(), "approved");
    session = login(owner);
  }

  @Test
  void metadataIsRemovedAndPhotoIsTurnedUpright() throws Exception {
    byte[] original = photo("phone.jpg");
    assertThat(text(original)).contains("SecretCamera", "Exif");
    uploadPhoto(session, "me.jpg", original).andExpect(status().isNoContent());

    byte[] stored = download("/me/photo");
    assertThat(text(stored)).doesNotContain("SecretCamera", "Exif");
    var image = ImageIO.read(new ByteArrayInputStream(stored));
    assertThat(image.getWidth()).isEqualTo(40);
    assertThat(image.getHeight()).isEqualTo(80);
    assertThat(new Color(image.getRGB(20, 10)).getRed()).isGreaterThan(180);
    assertThat(new Color(image.getRGB(20, 70)).getBlue()).isGreaterThan(180);
  }

  @Test
  void webpAndPngBecomeJpegOfLimitedSize() throws Exception {
    uploadPhoto(session, "me.webp", photo("plain.webp")).andExpect(status().isNoContent());
    var webp = ImageIO.read(new ByteArrayInputStream(download("/me/photo")));
    assertThat(webp.getWidth()).isEqualTo(80);

    uploadPhoto(session, "me.png", photo("transparent.png")).andExpect(status().isNoContent());
    var png = ImageIO.read(new ByteArrayInputStream(download("/me/photo")));
    assertThat(png.getWidth()).isEqualTo(1024);
    assertThat(png.getHeight()).isEqualTo(512);
    assertThat(new Color(png.getRGB(5, 5))).isEqualTo(Color.WHITE);
  }

  @Test
  void fakeFilesAreRejected() throws Exception {
    byte[] jpeg = photo("phone.jpg");
    byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
    byte[] disguised = Arrays.copyOf(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, 300);
    byte[] gif = "GIF89a".getBytes(StandardCharsets.UTF_8);
    for (byte[] fake :
        new byte[][] {
          html, disguised, gif, new byte[0], Arrays.copyOf(jpeg, 200), photo("bomb.png")
        }) {
      uploadPhoto(session, "me.jpg", fake)
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("photo_invalid"));
    }
    get(session, "/me/photo").andExpect(status().isNotFound());
  }

  @Test
  void dataHiddenAfterTheImageIsDropped() throws Exception {
    byte[] jpeg = photo("phone.jpg");
    byte[] extra = "<?php evil ?>".getBytes(StandardCharsets.UTF_8);
    byte[] combined = Arrays.copyOf(jpeg, jpeg.length + extra.length);
    System.arraycopy(extra, 0, combined, jpeg.length, extra.length);
    uploadPhoto(session, "me.jpg", combined).andExpect(status().isNoContent());
    assertThat(text(download("/me/photo"))).doesNotContain("evil");
  }

  @Test
  void replacedPhotoDisappearsFromStorage() throws Exception {
    uploadPhoto(session, "me.jpg", photo("phone.jpg"));
    UUID first = photoId();
    assertThat(s3.headObject(b -> b.bucket("mezun-test").key(first.toString()))).isNotNull();
    uploadPhoto(session, "me.webp", photo("plain.webp"));
    UUID second = photoId();
    assertThat(second).isNotEqualTo(first);
    awaitDeleted(first);

    delete(session, "/me/photo", null).andExpect(status().isNoContent());
    awaitDeleted(second);
    get(session, "/me/photo").andExpect(status().isNotFound());
  }

  @Test
  void colleaguesSeePhotoAndGuestsDoNot() throws Exception {
    uploadPhoto(null, "me.jpg", photo("phone.jpg")).andExpect(status().isUnauthorized());
    uploadPhoto(session, "me.jpg", photo("phone.jpg"));
    String path = "/alumni/" + owner.id() + "/photo";
    get(login(member(school.gen2023(), "approved")), path)
        .andExpect(status().isOk())
        .andExpect(MockMvcResultMatchers.content().contentType(MediaType.IMAGE_JPEG));
    get(null, path).andExpect(status().isUnauthorized());
  }

  private byte[] download(String path) throws Exception {
    return get(session, path)
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsByteArray();
  }

  private UUID photoId() {
    return id("select photo_id from profiles where user_id = ?", owner.id());
  }

  private void awaitDeleted(UUID id) {
    Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          assertThat(count("select count(*) from files where id = ?", id)).isZero();
          org.assertj.core.api.Assertions.assertThatThrownBy(
                  () -> s3.headObject(b -> b.bucket("mezun-test").key(id.toString())))
              .isInstanceOf(NoSuchKeyException.class);
        });
  }

  private static String text(byte[] data) {
    return new String(data, StandardCharsets.ISO_8859_1);
  }
}
