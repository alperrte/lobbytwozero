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
 *
 * <p>Dosya kullanıcıdan geldiği için güvenilmezdir: her uzunluk ve konum, okunmadan önce dizinin sınırlarına karşı
 * denetlenir.
 */
final class ExifOrientation {

	/** Dönüşüm gerektirmeyen yön. */
	static final int UPRIGHT = 1;

	/** Geçerli en büyük EXIF yön değeri; yön 1-8 arasındadır. */
	private static final int MAX_ORIENTATION = 8;
	/** Bu yönden itibaren (5-8) görüntü çeyrek tur döner; genişlik ile yükseklik yer değiştirir. */
	private static final int FIRST_QUARTER_TURN_ORIENTATION = 5;

	private static final int START_OF_SCAN = 0xDA;
	private static final int END_OF_IMAGE = 0xD9;
	private static final int APP1 = 0xE1;
	/** Her JPEG bölümü 0xFF baytıyla başlar; ardından işaret baytı gelir. */
	private static final int MARKER_PREFIX = 0xFF;
	/** İşaretli {@code byte}'ı 0-255 aralığında okumak için maske. */
	private static final int UNSIGNED_BYTE_MASK = 0xFF;
	private static final int BITS_PER_BYTE = 8;
	/** Dosya başındaki SOI işareti (0xFF 0xD8) 2 bayttır; bölümler ondan sonra başlar. */
	private static final int SOI_LENGTH = 2;
	/** Bölüm başlığı: 0xFF, işaret baytı ve 2 baytlık (büyük-endian) uzunluk. */
	private static final int SEGMENT_HEADER_LENGTH = 4;
	/** İşaret baytının bölüm başından uzaklığı. */
	private static final int MARKER_OFFSET = 1;
	/** Uzunluk alanının bölüm başından uzaklığı; alan 2 bayttır ve kendi baytlarını da sayar. */
	private static final int LENGTH_OFFSET = 2;
	private static final int LENGTH_FIELD_SIZE = 2;
	private static final byte[] EXIF_ID = { 'E', 'x', 'i', 'f', 0, 0 };
	private static final int ORIENTATION_TAG = 0x0112;
	/** TIFF alan türü SHORT (2 baytlık işaretsiz tam sayı); yön etiketi bu türdedir. */
	private static final int SHORT_TYPE = 3;
	/** Bir dizin girdisi: etiket (2) + tür (2) + sayı (4) + değer (4) bayt. */
	private static final int ENTRY_SIZE = 12;
	/** Girdi içinde türün ve değerin uzaklıkları (etiket girdi başındadır). */
	private static final int ENTRY_TYPE_OFFSET = 2;
	private static final int ENTRY_VALUE_OFFSET = 8;
	/** Dizinin başındaki girdi sayısı alanı (2 bayt). */
	private static final int ENTRY_COUNT_SIZE = 2;
	/** TIFF başlığı: bayt sırası (2), sabit 42 (2), ilk dizinin konumu (4). */
	private static final int TIFF_HEADER_SIZE = 8;
	/** İlk dizin konumunun TIFF başlığındaki uzaklığı. */
	private static final int FIRST_DIRECTORY_OFFSET = 4;
	private static final short LITTLE_ENDIAN_MARK = 0x4949;
	private static final short BIG_ENDIAN_MARK = 0x4D4D;

	private ExifOrientation() {
	}

	/**
	 * JPEG baytlarındaki EXIF yönünü (1-8) okur; EXIF yoksa, bozuksa ya da yön geçersizse {@link #UPRIGHT} döner.
	 * Bölümler sırayla gezilir; piksel verisinin başladığı tarama bölümüne ({@code SOS}) ya da dosya sonuna gelinirse
	 * EXIF bulunmamış demektir.
	 */
	static int read(byte[] jpeg) {
		int position = SOI_LENGTH;
		while (position + SEGMENT_HEADER_LENGTH <= jpeg.length && (jpeg[position] & UNSIGNED_BYTE_MASK) == MARKER_PREFIX) {
			int marker = jpeg[position + MARKER_OFFSET] & UNSIGNED_BYTE_MASK;
			if (marker == START_OF_SCAN || marker == END_OF_IMAGE) {
				return UPRIGHT;
			}
			int segmentLength = (jpeg[position + LENGTH_OFFSET] & UNSIGNED_BYTE_MASK) << BITS_PER_BYTE
					| jpeg[position + LENGTH_OFFSET + 1] & UNSIGNED_BYTE_MASK;
			int payload = position + SEGMENT_HEADER_LENGTH;
			int payloadLength = segmentLength - LENGTH_FIELD_SIZE;
			// Bildirilen uzunluk dosyayı aşıyorsa ya da kendi uzunluk alanından küçükse bölüm bozuktur: okumadan vazgeç.
			if (segmentLength < LENGTH_FIELD_SIZE || payload + payloadLength > jpeg.length) {
				return UPRIGHT;
			}
			if (marker == APP1 && isExif(jpeg, payload, payloadLength)) {
				// TIFF yapısı "Exif\0\0" kimliğinden sonra başlar; konumlar bu yapının başına göredir.
				return fromTiff(ByteBuffer.wrap(jpeg, payload + EXIF_ID.length, payloadLength - EXIF_ID.length).slice());
			}
			position = payload + payloadLength;
		}
		return UPRIGHT;
	}

	/**
	 * Yönü piksellere uygular; 5-8 değerlerinde genişlik ile yükseklik yer değiştirir. Dönüşüm gerekmiyorsa ({@code 1} ya da
	 * geçersiz değer) aynı görüntü döner. Saydam kaynak saydamlığını korur.
	 */
	static BufferedImage apply(BufferedImage source, int orientation) {
		if (orientation <= UPRIGHT || orientation > MAX_ORIENTATION) {
			return source;
		}
		int width = source.getWidth();
		int height = source.getHeight();
		boolean quarterTurn = orientation >= FIRST_QUARTER_TURN_ORIENTATION;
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

	/**
	 * EXIF yönünü (2-8) çizim dönüşümüne çevirir. Katsayı sırası {@code (m00, m10, m01, m11, m02, m12)}'dir:
	 * 2 yatay ayna, 3 180°, 4 dikey ayna, 5 köşegen (transpoze), 6 saat yönünde 90°, 7 ters köşegen, 8 saat yönünün
	 * tersine 90°. Çağıran yalnız 2-8 gönderdiğinden {@code default} kolu 8'dir.
	 */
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

	/** Bölüm gerçekten EXIF mi: kimlik ({@code Exif\0\0}) ve en az bir TIFF başlığı sığmalıdır. */
	private static boolean isExif(byte[] jpeg, int payload, int payloadLength) {
		return payloadLength >= EXIF_ID.length + TIFF_HEADER_SIZE
				&& Arrays.equals(jpeg, payload, payload + EXIF_ID.length, EXIF_ID, 0, EXIF_ID.length);
	}

	/**
	 * TIFF yapısının ilk dizininde yön etiketini arar. Bayt sırası başlıktaki işaretten (II küçük, MM büyük-endian)
	 * belirlenir; tanınmayan işaret, dizin konumunun ya da girdilerin yapı dışına taşması "dönüşüm yok" demektir.
	 */
	private static int fromTiff(ByteBuffer tiff) {
		short byteOrder = tiff.getShort(0);
		if (byteOrder == LITTLE_ENDIAN_MARK) {
			tiff.order(ByteOrder.LITTLE_ENDIAN);
		} else if (byteOrder != BIG_ENDIAN_MARK) {
			return UPRIGHT;
		}
		// Konum 32 bit işaretsizdir; long'a çevrilir ki sınır karşılaştırmasındaki toplama int taşmasına uğramasın.
		long firstDirectory = Integer.toUnsignedLong(tiff.getInt(FIRST_DIRECTORY_OFFSET));
		if (firstDirectory < TIFF_HEADER_SIZE || firstDirectory + ENTRY_COUNT_SIZE > tiff.limit()) {
			return UPRIGHT;
		}
		int directory = (int) firstDirectory;
		int entries = Short.toUnsignedInt(tiff.getShort(directory));
		for (int index = 0; index < entries; index++) {
			int entry = directory + ENTRY_COUNT_SIZE + index * ENTRY_SIZE;
			if (entry + ENTRY_SIZE > tiff.limit()) {
				return UPRIGHT;
			}
			if (Short.toUnsignedInt(tiff.getShort(entry)) == ORIENTATION_TAG
					&& Short.toUnsignedInt(tiff.getShort(entry + ENTRY_TYPE_OFFSET)) == SHORT_TYPE) {
				int value = Short.toUnsignedInt(tiff.getShort(entry + ENTRY_VALUE_OFFSET));
				return value >= UPRIGHT && value <= MAX_ORIENTATION ? value : UPRIGHT;
			}
		}
		return UPRIGHT;
	}
}
