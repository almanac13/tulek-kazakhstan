package kz.mezun.file;

import com.drew.imaging.ImageMetadataReader;
import com.drew.imaging.ImageProcessingException;
import com.drew.metadata.MetadataException;
import com.drew.metadata.exif.ExifIFD0Directory;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.concurrent.Semaphore;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import kz.mezun.common.ApiException;
import org.springframework.stereotype.Component;

/**
 * Проверяет фото по содержимому, а не по имени и Content-Type, и собирает новый JPEG из точек
 * изображения. Метаданные и посторонние данные из исходного файла в результат не попадают.
 */
@Component
class PhotoProcessor {

  private static final int MAX_SIDE = 1024;
  private static final long MAX_PIXELS = 50_000_000;
  private static final float QUALITY = 0.85f;

  /** Распаковка большого снимка занимает до 200 МБ памяти. */
  private final Semaphore decoding = new Semaphore(2);

  byte[] process(byte[] original) {
    String format = format(original);
    decoding.acquireUninterruptibly();
    try {
      return encode(normalize(decode(original, format), orientation(original)));
    } catch (IOException | RuntimeException e) {
      // Декодеры на повреждённых файлах бросают самые разные исключения.
      throw ApiException.badRequest("photo_invalid");
    } finally {
      decoding.release();
    }
  }

  private static String format(byte[] data) {
    if (startsWith(data, 0, 0xFF, 0xD8, 0xFF)) {
      return "jpeg";
    }
    if (startsWith(data, 0, 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n')) {
      return "png";
    }
    if (startsWith(data, 0, 'R', 'I', 'F', 'F') && startsWith(data, 8, 'W', 'E', 'B', 'P')) {
      return "webp";
    }
    throw ApiException.badRequest("photo_invalid");
  }

  private static boolean startsWith(byte[] data, int offset, int... signature) {
    if (data.length < offset + signature.length) {
      return false;
    }
    for (int i = 0; i < signature.length; i++) {
      if ((data[offset + i] & 0xFF) != signature[i]) {
        return false;
      }
    }
    return true;
  }

  private static BufferedImage decode(byte[] data, String format) throws IOException {
    ImageReader reader = ImageIO.getImageReadersByFormatName(format).next();
    try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
      reader.setInput(input, true, true);
      // Размер известен до распаковки: маленький файл может развернуться в гигабайты.
      long width = reader.getWidth(0);
      long height = reader.getHeight(0);
      if (width * height > MAX_PIXELS) {
        throw new IOException("Too many pixels");
      }
      return reader.read(0);
    } finally {
      reader.dispose();
    }
  }

  private static int orientation(byte[] data) {
    try {
      var directory =
          ImageMetadataReader.readMetadata(new ByteArrayInputStream(data))
              .getFirstDirectoryOfType(ExifIFD0Directory.class);
      return directory != null && directory.containsTag(ExifIFD0Directory.TAG_ORIENTATION)
          ? directory.getInt(ExifIFD0Directory.TAG_ORIENTATION)
          : 1;
    } catch (ImageProcessingException | IOException | MetadataException e) {
      return 1;
    }
  }

  /** Уменьшает и поворачивает так, как снимок показывает телефон. Прозрачность становится белой. */
  private static BufferedImage normalize(BufferedImage source, int orientation) {
    int w = source.getWidth();
    int h = source.getHeight();
    double scale = Math.min(1, (double) MAX_SIDE / Math.max(w, h));
    boolean swapped = orientation >= 5 && orientation <= 8;
    int outWidth = Math.max(1, (int) Math.round((swapped ? h : w) * scale));
    int outHeight = Math.max(1, (int) Math.round((swapped ? w : h) * scale));

    AffineTransform transform = new AffineTransform();
    transform.scale(scale, scale);
    transform.concatenate(
        switch (orientation) {
          case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
          case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
          case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
          case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
          case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
          case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
          case 8 -> new AffineTransform(0, -1, 1, 0, 0, w);
          default -> new AffineTransform();
        });

    var result = new BufferedImage(outWidth, outHeight, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = result.createGraphics();
    graphics.setColor(Color.WHITE);
    graphics.fillRect(0, 0, outWidth, outHeight);
    graphics.setRenderingHint(
        RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    graphics.drawImage(source, transform, null);
    graphics.dispose();
    return result;
  }

  private static byte[] encode(BufferedImage image) throws IOException {
    ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    var bytes = new ByteArrayOutputStream();
    try (var output = ImageIO.createImageOutputStream(bytes)) {
      writer.setOutput(output);
      ImageWriteParam param = writer.getDefaultWriteParam();
      param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      param.setCompressionQuality(QUALITY);
      writer.write(null, new IIOImage(image, null, null), param);
    } finally {
      writer.dispose();
    }
    return bytes.toByteArray();
  }
}
