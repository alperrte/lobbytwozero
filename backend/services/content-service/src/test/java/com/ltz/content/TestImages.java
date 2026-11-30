package com.ltz.content;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import javax.imageio.ImageIO;

/** Testler için bellekte küçük görseller ve görsel gibi görünen zararlı yükler üretir. */
public final class TestImages {

	private TestImages() {
	}

	public static byte[] image(String format, int width, int height, int type) throws IOException {
		BufferedImage image = new BufferedImage(width, height, type);
		for (int x = 0; x < width; x++) {
			image.setRGB(x, 0, 0x336699 + x);
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(image, format, out);
		return out.toByteArray();
	}

	public static byte[] png(int width, int height) throws IOException {
		return image("png", width, height, BufferedImage.TYPE_INT_RGB);
	}

	public static byte[] jpeg(int width, int height) throws IOException {
		return image("jpeg", width, height, BufferedImage.TYPE_INT_RGB);
	}

	/** Sol yarısı kırmızı, sağ yarısı mavi JPEG; başına yalnız EXIF yön etiketi taşıyan bir APP1 bölümü eklenir. */
	public static byte[] jpegWithOrientation(int width, int height, int orientation) throws IOException {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		for (int x = 0; x < width; x++) {
			for (int y = 0; y < height; y++) {
				image.setRGB(x, y, x < width / 2 ? 0xFF0000 : 0x0000FF);
			}
		}
		ByteArrayOutputStream plain = new ByteArrayOutputStream();
		ImageIO.write(image, "jpeg", plain);
		byte[] jpeg = plain.toByteArray();
		byte[] exif = { (byte) 0xFF, (byte) 0xE1, 0, 34, 'E', 'x', 'i', 'f', 0, 0, 'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1,
				0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, 0, 0, 0, 0 };
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(jpeg, 0, 2);
		out.write(exif);
		out.write(jpeg, 2, jpeg.length - 2);
		return out.toByteArray();
	}

	public static byte[] gif(int width, int height) throws IOException {
		return image("gif", width, height, BufferedImage.TYPE_INT_RGB);
	}

	/** Betik içeren SVG: tarayıcıda açılırsa çalışır; sunucu reddetmelidir. */
	public static byte[] svgWithScript() {
		return "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"10\" height=\"10\"><script>alert(1)</script></svg>"
				.getBytes(StandardCharsets.UTF_8);
	}

	public static byte[] html() {
		return "<!doctype html><html><body><script>alert(1)</script></body></html>".getBytes(StandardCharsets.UTF_8);
	}
}
