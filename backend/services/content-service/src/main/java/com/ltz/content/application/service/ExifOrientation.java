package com.ltz.content.application.service;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * JPEG'in EXIF yön etiketi (0x0112). Yeniden kodlama EXIF'i (konum dahil) attığından, telefon fotoğrafları yan dönük
 * görünmesin diye yön kodlamadan önce piksellere uygulanır. Yalnız ilk EXIF (APP1) bölümünün ilk dizinine bakılır; bozuk
 * ya da eksik veri "dönüşüm yok" sayılır ve hiçbir okuma bölümün dışına çıkmaz.
 */
final class ExifOrientation {

	/** Dönüşüm gerektirmeyen yön. */
	static final int UPRIGHT = 1;

	private static final int START_OF_SCAN = 0xDA;
	private static final int END_OF_IMAGE = 0xD9;
	private static final int APP1 = 0xE1;
	private static final byte[] EXIF_ID = { 'E', 'x', 'i', 'f', 0, 0 };
	private static final int ORIENTATION_TAG = 0x0112;
	private static final int SHORT_TYPE = 3;
	private static final int ENTRY_SIZE = 12;
	private static final int TIFF_HEADER_SIZE = 8;
	private static final short LITTLE_ENDIAN_MARK = 0x4949;
	private static final short BIG_ENDIAN_MARK = 0x4D4D;

	private ExifOrientation() {
	}

	static int read(byte[] jpeg) {
		int position = 2; // SOI
		while (position + 4 <= jpeg.length && (jpeg[position] & 0xFF) == 0xFF) {
			int marker = jpeg[position + 1] & 0xFF;
			if (marker == START_OF_SCAN || marker == END_OF_IMAGE) {
				return UPRIGHT;
			}
			int segmentLength = (jpeg[position + 2] & 0xFF) << 8 | jpeg[position + 3] & 0xFF;
			int payload = position + 4;
			int payloadLength = segmentLength - 2;
			if (segmentLength < 2 || payload + payloadLength > jpeg.length) {
				return UPRIGHT;
			}
			if (marker == APP1 && isExif(jpeg, payload, payloadLength)) {
				return fromTiff(ByteBuffer.wrap(jpeg, payload + EXIF_ID.length, payloadLength - EXIF_ID.length).slice());
			}
			position = payload + payloadLength;
		}
		return UPRIGHT;
	}

	/** Yönü piksellere uygular; 5-8 değerlerinde genişlik ile yükseklik yer değiştirir. */
	static BufferedImage apply(BufferedImage source, int orientation) {
		if (orientation <= UPRIGHT || orientation > 8) {
			return source;
		}
		int width = source.getWidth();
		int height = source.getHeight();
		boolean quarterTurn = orientation >= 5;
		BufferedImage target = new BufferedImage(quarterTurn ? height : width, quarterTurn ? width : height,
				source.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
		Graphics2D graphics = target.createGraphics();
		try {
			graphics.drawImage(source, transform(orientation, width, height), null);
		} finally {
			graphics.dispose();
		}
		return target;
	}

	private static AffineTransform transform(int orientation, int width, int height) {
		return switch (orientation) {
			case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
			case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
			case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
			case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
			case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);
			case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
			default -> new AffineTransform(0, -1, 1, 0, 0, width);
		};
	}

	private static boolean isExif(byte[] jpeg, int payload, int payloadLength) {
		return payloadLength >= EXIF_ID.length + TIFF_HEADER_SIZE
				&& Arrays.equals(jpeg, payload, payload + EXIF_ID.length, EXIF_ID, 0, EXIF_ID.length);
	}

	private static int fromTiff(ByteBuffer tiff) {
		short byteOrder = tiff.getShort(0);
		if (byteOrder == LITTLE_ENDIAN_MARK) {
			tiff.order(ByteOrder.LITTLE_ENDIAN);
		} else if (byteOrder != BIG_ENDIAN_MARK) {
			return UPRIGHT;
		}
		long firstDirectory = Integer.toUnsignedLong(tiff.getInt(4));
		if (firstDirectory < TIFF_HEADER_SIZE || firstDirectory + 2 > tiff.limit()) {
			return UPRIGHT;
		}
		int directory = (int) firstDirectory;
		int entries = Short.toUnsignedInt(tiff.getShort(directory));
		for (int index = 0; index < entries; index++) {
			int entry = directory + 2 + index * ENTRY_SIZE;
			if (entry + ENTRY_SIZE > tiff.limit()) {
				return UPRIGHT;
			}
			if (Short.toUnsignedInt(tiff.getShort(entry)) == ORIENTATION_TAG
					&& Short.toUnsignedInt(tiff.getShort(entry + 2)) == SHORT_TYPE) {
				int value = Short.toUnsignedInt(tiff.getShort(entry + 8));
				return value >= UPRIGHT && value <= 8 ? value : UPRIGHT;
			}
		}
		return UPRIGHT;
	}
}
