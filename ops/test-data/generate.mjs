#!/usr/bin/env node
/**
 * LTZ test verisi üreteci.
 *
 * Yalnız ayrık `ltz-testdata` yığınının Postgres konteynerine yazar (ltz-dev'e asla dokunmaz).
 * Oyun ve donanım kataloğu önceden yüklenmiş ve tüm servis migration'ları uygulanmış olmalıdır.
 * Veri deterministiktir: aynı tohum ve aynı katalog aynı satırları üretir.
 *
 * Kullanım: node ops/test-data/generate.mjs [--container ltz-testdata-postgres-1] [--reset] [--dry-run]
 *   --reset  hedef veritabanlarındaki üretilmiş satırları siler (migration ve katalog tabloları kalır)
 *
 * Gizli değer içermez: hesapların parola özeti boş (NULL) yazılır; `insert.mjs` aktarım sırasında
 * DEV_ACCOUNTS_PASSWORD ile doldurur. TOTP, OTP, oturum, outbox ve mail içeriği satırı üretilmez.
 */
import { spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import { fileURLToPath } from "node:url";

export const ANCHOR = Date.parse("2026-12-21T09:00:00Z");
export const SEED = 20261221;
export const MOCK_DOMAIN = "example.com";
const DAY = 86_400_000;
const HOUR = 3_600_000;
const MIN = 60_000;

// ---------- deterministik yardımcılar ----------

export function rngFrom(seed) {
  let a = seed >>> 0;
  const next = () => {
    a = (a + 0x6d2b79f5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  const r = {
    next,
    int: (min, max) => min + Math.floor(next() * (max - min + 1)),
    chance: (p) => next() < p,
    pick: (arr) => arr[Math.floor(next() * arr.length)],
    weighted: (arr, weightOf) => {
      const total = arr.reduce((s, x) => s + weightOf(x), 0);
      let roll = next() * total;
      for (const x of arr) {
        roll -= weightOf(x);
        if (roll <= 0) return x;
      }
      return arr[arr.length - 1];
    },
    sample: (arr, n) => {
      const copy = arr.slice();
      const out = [];
      while (out.length < n && copy.length) out.push(copy.splice(Math.floor(next() * copy.length), 1)[0]);
      return out;
    },
    uuid: () => {
      const b = Array.from({ length: 16 }, () => Math.floor(next() * 256));
      b[6] = (b[6] & 0x0f) | 0x40;
      b[8] = (b[8] & 0x3f) | 0x80;
      const h = b.map((x) => x.toString(16).padStart(2, "0")).join("");
      return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
    },
    hex: (len) => Array.from({ length: len }, () => Math.floor(next() * 16).toString(16)).join(""),
  };
  return r;
}

export const sha256 = (text) => createHash("sha256").update(text, "utf8").digest("hex");

export function lit(value) {
  if (value === null || value === undefined) return "NULL";
  if (typeof value === "boolean") return value ? "true" : "false";
  if (typeof value === "number") {
    if (!Number.isFinite(value)) throw new Error("sayı sonlu olmalı");
    return String(value);
  }
  if (value instanceof Date) return `'${value.toISOString()}'`;
  if (Array.isArray(value)) return value.length ? `ARRAY[${value.map(lit).join(",")}]::text[]` : "'{}'::text[]";
  if (typeof value === "object" && value.json !== undefined) return `${lit(JSON.stringify(value.json))}::jsonb`;
  const text = String(value);
  if (text.includes("\u0000")) throw new Error("NUL karakteri yazılamaz");
  return `'${text.replaceAll("'", "''")}'`;
}

export const ts = (ms) => new Date(Math.round(ms));
export const json = (value) => ({ json: value });

/** user-service UserProfile.normalize ile aynı: Locale.ROOT küçük harf, i̇ ve ı → i. */
export const normalizeDisplayName = (text) => text.toLowerCase().replaceAll("i̇", "i").replaceAll("ı", "i");

const TR_MAP = { ç: "c", ğ: "g", ı: "i", İ: "i", ö: "o", ş: "s", ü: "u", Ç: "c", Ğ: "g", Ö: "o", Ş: "s", Ü: "u" };
export const asciiSlug = (text) =>
  text
    .replace(/[çğıİöşüÇĞÖŞÜ]/g, (c) => TR_MAP[c])
    .toLowerCase()
    .normalize("NFKD")
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");

export function maskEmail(email) {
  const [local, domain] = email.split("@");
  return `${local[0]}***@${domain}`;
}

/** Çok satırlı INSERT; büyük tablolar 400 satırlık parçalara bölünür. */
export function insertSql(table, cols, rows) {
  if (!rows.length) return "";
  const out = [];
  for (let i = 0; i < rows.length; i += 400) {
    const chunk = rows.slice(i, i + 400).map((row) => `(${cols.map((c) => lit(row[c])).join(",")})`);
    out.push(`insert into ${table} (${cols.join(",")}) values\n${chunk.join(",\n")};`);
  }
  return out.join("\n");
}

// ---------- içerik havuzları ----------

const FIRST_NAMES = [
  "Mert", "Elif", "Can", "Zeynep", "Burak", "Ayşe", "Emre", "Selin", "Kaan", "Deniz", "Oğuz", "Ece", "Barış", "Melis",
  "Onur", "İrem", "Serkan", "Gizem", "Tolga", "Buse", "Umut", "Derya", "Cem", "Ezgi", "Berk", "Pelin", "Yusuf", "Nazlı",
  "Furkan", "Ceren", "Alp", "Defne", "Emir", "Damla", "Arda", "Sude", "Kerem", "Yağmur", "Batuhan", "Esra", "Ozan",
  "Merve", "Efe", "Gamze", "Taha", "Büşra", "Sinan", "Tuğçe", "Hakan", "İpek", "Volkan", "Aslı", "Erdem", "Cansu",
  "Koray", "Seda", "Doruk", "Beril", "Anıl", "Ilgın",
];
const LAST_NAMES = [
  "Yılmaz", "Kaya", "Demir", "Şahin", "Çelik", "Yıldız", "Öztürk", "Aydın", "Özdemir", "Arslan", "Doğan", "Kılıç",
  "Aslan", "Çetin", "Kara", "Koç", "Kurt", "Özkan", "Şimşek", "Polat", "Korkmaz", "Erdoğan", "Güneş", "Aksoy", "Tekin",
  "Uçar", "Bulut", "Keskin", "Ünal", "Taş", "Er", "Avcı", "Karaca", "Güler", "Sarı", "Toprak", "Bozkurt", "Ateş",
];
const HANDLE_WORDS = [
  "wolf", "raven", "nova", "ghost", "pixel", "storm", "blaze", "shadow", "frost", "viper", "lynx", "atlas", "echo",
  "orion", "drift", "rogue", "titan", "falcon", "zephyr", "cobra", "kuzgun", "bozkurt", "kartal", "simsek", "firtina",
  "yildiz", "golge", "kaplan", "ejder", "akinci",
];
const BIOS = [
  "Akşamları rekabetçi FPS, hafta sonu uzun RPG oturumları.",
  "Hikâyesi güçlü oyunların peşindeyim. Spoiler vermeyin lütfen.",
  "Co-op oyunlar için her zaman müsaitim, mikrofonum var.",
  "Strateji ve şehir kurma oyunlarına gömülmüş bir mühendis.",
  "Indie oyun avcısı. Steam indirimlerini kaçırmam.",
  "Soulslike bağımlısı. Her boss'u en az on kez denerim.",
  "Sadece hafta sonları oynuyorum, takım arıyorum.",
  "Retro oyunlar ve platformlar benim için hâlâ bir numara.",
  "Kendi bilgisayarımı topladım, donanım sohbetlerine açığım.",
  "Hayatta kalma oyunlarında üs kurmayı seven biri.",
  "Arkadaşlarla parti oyunları ve gece yarısı turnuvaları.",
  "Yarış oyunları ve direksiyon seti tutkunu.",
  "Başarım avcısı: yüzde yüz bitirmeden bırakmam.",
  "Açık dünya haritasında kaybolmayı severim.",
  "",
];
const PLAYER_TYPES = ["CASUAL", "COMPETITIVE", "STORY", "SOCIAL", "COLLECTOR", "EXPLORER", "COMPLETIONIST", "STRATEGIST", "TEAM_PLAYER", "CREATIVE", "SPEEDRUNNER", "HARDCORE"];
const GENRE_CODES = ["action", "adventure", "rpg", "action-rpg", "strategy", "rts", "turn-based", "simulation", "city-builder", "racing", "sports", "fighting", "shooter", "fps", "tps", "battle-royale", "mmo", "moba", "survival", "horror", "puzzle", "platformer", "metroidvania", "roguelike", "soulslike", "sandbox", "open-world", "stealth", "coop", "narrative", "indie", "retro", "fantasy", "sci-fi"];
const PLATFORM_CODES = ["steam", "epic-games", "gog", "ea-app", "ubisoft-connect", "battle-net", "xbox-app", "pc", "steam-deck", "playstation-5", "playstation-4", "xbox-series", "nintendo-switch", "android", "ios", "meta-quest", "geforce-now"];
const COUNTRIES = [["TR", 80], ["DE", 6], ["NL", 3], ["AZ", 3], ["GB", 2], ["US", 2], ["FR", 2], ["CY", 2]];

const REVIEW_OPEN = {
  pos: [
    "{game} beklediğimden çok daha iyi çıktı.",
    "{game} son yıllarda oynadığım en keyifli oyunlardan biri.",
    "Uzun süredir {game} kadar sürükleyici bir oyun oynamamıştım.",
    "{game} için aldığım her kuruşa değdi.",
    "Arkadaş tavsiyesiyle başladığım {game} beni tamamen içine çekti.",
  ],
  mid: [
    "{game} iyi fikirlere sahip ama her şeyi tam oturtamamış.",
    "{game} ile ilgili duygularım karışık.",
    "{game} başta yavaş açılıyor, sonra toparlıyor.",
    "İndirimde aldım, {game} tam fiyatına değer mi emin değilim.",
  ],
  neg: [
    "{game} maalesef beklentimi karşılamadı.",
    "{game} için çok heyecanlıydım ama hayal kırıklığı oldu.",
    "{game} kâğıt üzerinde iyi görünüyor, oynanışta sıkıyor.",
  ],
};
const REVIEW_GENRE = {
  rpg: ["Karakter gelişimi ve yan görevler gerçekten dolu dolu.", "Diyaloglardaki seçimlerin sonuçları hissediliyor.", "Yetenek ağacı çok esnek, her oyunda farklı bir yapı denedim."],
  shooter: ["Silah hissi ve ses tasarımı çok tatmin edici.", "Çatışmalar hızlı, harita tasarımı akıllıca.", "Nişan alma ve geri tepme dengesi yerinde."],
  strategy: ["Her kararın bir bedeli var, plan yapmayı sevenlere göre.", "Yapay zekâ zorlayıcı, kolay kolay alt edilmiyor.", "Ekonomi ve askeri tarafın dengesi iyi kurulmuş."],
  adventure: ["Bulmacalar zorlayıcı ama adil.", "Atmosfer ve müzikler hikâyeyi taşıyor.", "Keşif hissi çok güçlü, her köşede bir şey var."],
  racing: ["Araç sürüşü ve fizik oldukça tatmin edici.", "Pist çeşitliliği iyi, direksiyonla ayrı bir keyif.", "Hasar modeli ve çarpışmalar çok eğlenceli."],
  survival: ["Kaynak toplama döngüsü bağımlılık yapıyor.", "Arkadaşlarla üs kurmak oyunu ikiye katlıyor.", "İlk saatler zor ama öğrenince açılıyor."],
  action: ["Dövüş sistemi akıcı, kombolar keyifli.", "Boss savaşları oyunun en güçlü yanı.", "Tempo neredeyse hiç düşmüyor."],
  indie: ["Küçük bir ekipten beklenmeyecek kadar özenli.", "Sanat tarzı çok kendine has.", "Kısa ama tadında bir deneyim."],
  generic: ["Grafikler yaşına göre gayet iyi duruyor.", "Optimizasyon fena değil, orta seviye sistemde akıcı.", "Kontroller ilk saatten sonra oturuyor."],
};
const REVIEW_CON = [
  "Tek eksiği bazı bölümlerin gereksiz uzatılmış olması.",
  "Arayüz biraz karışık, alışmak zaman alıyor.",
  "Arada performans düşüşleri yaşadım.",
  "Hikâyenin son kısmı aceleye gelmiş gibi.",
  "Çok oyunculu tarafı artık biraz ıssız.",
  "Türkçe dil desteği olsa çok daha iyi olurdu.",
];
const REVIEW_CLOSE = {
  pos: ["Kesinlikle tavsiye ederim.", "Türü seven herkes oynamalı.", "Bir sonraki oyunlarını da gözüm kapalı alırım."],
  mid: ["İndirimde alınabilir.", "Türün hayranlarına önerebilirim.", "Sabırlıysanız şans verin."],
  neg: ["Şimdilik önermiyorum.", "Birkaç yamadan sonra tekrar bakacağım.", "Paranızı başka bir oyuna harcayın."],
};
const FORUM_TOPICS = [
  { category: "QUESTION", title: "{game} için yeni başlayan biri neye dikkat etmeli?", body: "Oyuna yeni başladım, ilk saatlerde nelere odaklanmalıyım? Kaçırılmaması gereken bir şey var mı?" },
  { category: "QUESTION", title: "{game} performans ayarları önerisi", body: "Orta seviye bir sistemde 60 FPS'i sabit tutmak için hangi ayarları kısmak gerekiyor? Gölgeler mi, görüş mesafesi mi?" },
  { category: "GUIDE", title: "{game} başlangıç rehberi: ilk 10 saat", body: "İlk saatlerde yaptığım hatalardan çıkardığım notları topladım. Kaynakları erken harcamayın, yan görevleri ana hikâyeden önce bitirin ve ekipmanınızı düzenli yükseltin." },
  { category: "GENERAL", title: "{game} hakkında genel sohbet", body: "Oyunu bitirenler ne düşünüyor? Bence son bölüm beklenenden çok daha iyiydi, ama ortalarda biraz tempo düşüyor." },
  { category: "GUIDE", title: "{game} için en verimli ekipman kombinasyonu", body: "Birkaç farklı yapıyı denedim; bu kombinasyon hem hasar hem hayatta kalma açısından en dengeli olanı. Ayrıntıları aşağıya yazdım." },
  { category: "QUESTION", title: "{game} co-op modunda ilerleme paylaşılıyor mu?", body: "Arkadaşımla birlikte oynamak istiyoruz ama ilerlememin onun dünyasına aktarılıp aktarılmadığını bilmiyorum. Deneyen var mı?" },
  { category: "GENERAL", title: "{game} için en sevdiğiniz an hangisi?", body: "Spoiler vermeden anlatın: sizi en çok etkileyen sahne veya görev hangisiydi?" },
  { category: "SCREENSHOT", title: "{game} fotoğraf modundan kareler", body: "Fotoğraf modunda biraz vakit geçirdim, en beğendiğim kareleri paylaşıyorum. Siz de kendi karelerinizi ekleyin." },
];
const GENERAL_FORUMS = [
  { slug: "genel-sohbet", title: "Genel Sohbet", description: "Oyun dünyasından her konu: haberler, beklentiler, gündem." },
  { slug: "oyun-onerileri", title: "Oyun Önerileri", description: "Ne oynasam diye düşünenler için öneriler ve listeler." },
  { slug: "donanim-ve-performans", title: "Donanım ve Performans", description: "Sistem toplama, yükseltme ve oyun performansı üzerine sohbet." },
  { slug: "indirim-ve-kampanyalar", title: "İndirim ve Kampanyalar", description: "Mağaza indirimleri, paketler ve fırsatlar hakkında konuşmalar." },
];
const GENERAL_TOPICS = {
  "genel-sohbet": [
    ["2026'nın en iyi oyunu sizce hangisi?", "Yıl biterken herkesin listesini merak ediyorum. Benim için zor bir seçim oldu, ama ilk üçümü yazıyorum."],
    ["Tek oyunculu oyunlar geri mi dönüyor?", "Son dönemde çıkan hikâye odaklı oyunların sayısı arttı gibi geliyor. Siz ne düşünüyorsunuz?"],
    ["Bitiremediğiniz oyun listesi", "Kütüphanemde yarım kalan oyun sayısı korkutucu boyutta. Sizin listenizde neler var?"],
  ],
  "oyun-onerileri": [
    ["Arkadaşlarla oynanacak co-op önerisi", "Dört kişilik bir grubuz, hepimiz farklı türleri seviyoruz. Ortak noktada buluşabileceğimiz bir oyun arıyoruz."],
    ["Kısa ama etkileyici oyun önerileri", "Hafta sonu bitirilebilecek, 10 saati geçmeyen ama akılda kalan oyunlar arıyorum."],
    ["Soulslike türüne nereden başlamalı?", "Türü hep merak ettim ama zorluk gözümü korkutuyor. Başlangıç için hangisini önerirsiniz?"],
  ],
  "donanim-ve-performans": [
    ["1440p için ekran kartı tavsiyesi", "Bütçem sınırlı ama 1440p'de yüksek ayarlarda oynamak istiyorum. Hangi kartlara bakmalıyım?"],
    ["DDR4'ten DDR5'e geçmeye değer mi?", "Platform değiştirmeyi düşünüyorum. Oyunlarda gerçekten fark ediyor mu?"],
    ["Laptop mu masaüstü mü?", "Okul nedeniyle taşınabilirlik önemli ama oyun performansından da vazgeçmek istemiyorum."],
  ],
  "indirim-ve-kampanyalar": [
    ["Kış indiriminde neler aldınız?", "Sepetimde bekleyenleri sonunda aldım. Sizin aldıklarınızı da yazın, belki gözden kaçırdığım vardır."],
    ["Paket satışları gerçekten avantajlı mı?", "Bazı paketlerde oyunların yarısını zaten almış oluyorum. Nasıl değerlendiriyorsunuz?"],
  ],
};
const FEED_POSTS = [
  "Sonunda {game} oyununu bitirdim, final beni bayağı etkiledi.",
  "{game} için yeni bir karakterle baştan başladım, bu sefer farklı bir yol izleyeceğim.",
  "Bu akşam {game} oynayacak var mı? Discord'dayım.",
  "{game} indirime girmiş, kaçırmayın.",
  "{game} oyununda 50 saati geçtim, hâlâ keşfedecek yer var.",
  "Hafta sonu planı: {game} ve bol kahve.",
  "{game} başarımlarının yarısını tamamladım, geri kalanı çok zorlu görünüyor.",
  "Yeni ekran kartıyla {game} bambaşka görünüyor.",
];
const CONTENT_TYPE_POSTS = {
  GUIDES: [["{game}: gizli bölgeleri bulma rehberi", "Haritadaki işaretlenmemiş bölgelerin çoğuna ana hikâyenin ortalarında ulaşılabiliyor. Sırasıyla nasıl gideceğinizi adım adım yazdım."]],
  EASTER_EGGS: [["{game} içindeki gözden kaçan gönderme", "İkinci bölümdeki duvar yazısına yakından bakın: geliştiricilerin önceki oyununa açık bir selam var."]],
  EXPERIENCES: [["{game} ile ilk 20 saatim", "Başta sistemleri karmaşık buldum ama oturduktan sonra bırakamadım. Özellikle yan karakterlerin hikâyeleri çok iyi yazılmış."]],
};
const COMMENTS = [
  "Kesinlikle katılıyorum.", "Bence biraz abartılmış ama yine de güzel bir oyun.", "Bunu bilmiyordum, teşekkürler!",
  "Aynı sorunu ben de yaşadım, ekran kartı sürücüsünü güncelleyince düzeldi.", "Rehber için eline sağlık, çok işime yaradı.",
  "Ben de bu akşam başlayacağım.", "Bir sonraki indirimi bekleyeceğim.", "Co-op'ta çok daha eğlenceli bence.",
  "Zorluk ayarını bir kademe düşürmeyi dene.", "Ayarlarda V-Sync'i kapatınca takılmalar geçti.",
  "Hikâyesi için oynanır, oynanış ikinci planda kalıyor.", "Benim listemde de ilk üçte.", "Harika kareler olmuş!",
  "Spoiler uyarısı ekleyebilir misin?", "Katılmıyorum, bence oyunun en zayıf yanı bu.", "Discord linki var mı?",
  "Ben de aynı ayarlarla oynuyorum, sorunsuz.", "Bu yapıyı deneyeceğim, teşekkürler.", "Haklısın, ilk saatler gerçekten yavaş.",
  "İndirimde almıştım, pişman değilim.",
];
const REPLIES = ["Aynen öyle.", "Teşekkürler, deneyeceğim.", "Bende de aynısı oldu.", "Haklısın, gözden kaçırmışım.", "Katılıyorum.", "Daha detaylı anlatabilir misin?"];
const CHAT_SCRIPTS = [
  ["Akşam oyun var mı?", "Olur, 9 gibi girerim", "Tamamdır, Discord'da görüşürüz", "👍"],
  ["Yeni çıkan güncellemeyi gördün mü?", "Gördüm, yama notları uzunmuş", "Dengeleme değişiklikleri iyi gibi", "Akşam deneriz", "Olur"],
  ["İndirimde ne aldın?", "İki tane strateji oyunu aldım", "Bana da önerirsin artık", "Kesin, birlikte oynarız"],
  ["Dün geceki maç efsaneydi", "Son raund inanılmazdı", "Bir dahakine ben IGL olayım", "Tamam ama strateji sende 😄"],
  ["Ekran kartını değiştirdin mi sonunda?", "Evet, fark çok büyük", "Hangi modeli aldın?", "Profilime ekledim, bakabilirsin"],
  ["Bu hafta sonu müsait misin?", "Cumartesi olur, pazar ailemdeyim", "Cumartesi öğleden sonra başlayalım", "Anlaştık"],
  ["Şu bossu geçemedim bir türlü", "Hangi bölümdesin?", "Üçüncü bölümün sonu", "Kalkan kullanmayı dene, çok işe yarıyor", "Deneyeceğim teşekkürler"],
  ["Turnuvaya kayıt oldun mu?", "Daha olmadım, son gün ne zaman?", "Perşembe akşamı", "Tamam bu akşam hallederim"],
  ["Selam, LFP ilanını gördüm", "Selam, hâlâ birine ihtiyacımız var", "Mikrofonum var, rütbem orta seviye", "Harika, akşam ekleyeyim seni"],
  ["Kütüphanende o oyun var mı?", "Var ama hiç açmadım", "Birlikte başlayalım mı?", "Olur, yarın akşam"],
];
const GROUP_TITLES = ["Cuma Gecesi Ekibi", "Co-op Kulübü", "Strateji Masası", "Hafta Sonu Raid", "Indie Avcıları", "Rekabetçi Kadro", "Hikâye Severler", "Yarış Pisti"];
const GROUP_LINES = [
  "Herkes akşam müsait mi?", "Ben 10'dan sonra girebilirim", "Bu hafta hangi oyunu oynuyoruz?", "Oylama yapalım",
  "Yeni gelen arkadaşa hoş geldin 👋", "Turnuva için takım listesini yazdım", "Sunucu bağlantısı yine koptu",
  "Yarın erken kalkacağım, ben çıkıyorum", "Dün gece iyi oynadık", "Discord kanalını yeniledim",
];
const EMOJIS = ["👍", "😂", "🔥", "❤️", "😮"];
const LFP_DESCRIPTIONS = [
  "Akşamları düzenli oynayacak, iletişimi iyi takım arkadaşları arıyoruz.",
  "Rekabetçi modda rütbe kasmak için ciddi oyuncular arıyorum. Toksik olmayalım.",
  "Hikâye modunu baştan sona co-op bitirmek istiyorum, acele yok.",
  "Hafta sonu uzun oturumlar için ekip kuruyoruz, Türkçe iletişim.",
  "Yeni başladım, sabırlı ve keyif için oynayan biri olsun yeter.",
  "Turnuvaya hazırlanıyoruz, bir eksiğimiz var. Deneyimli oyuncu tercih edilir.",
  "Gece geç saatlerde oynayabilecek arkadaş arıyorum.",
  "Başarım avına çıkıyoruz, sabırlı birine ihtiyacımız var.",
];
const LFP_ROLES = ["Tank", "Destek", "Nişancı", "Takım lideri", "Keşifçi", "Hasar", "Şifacı", "Sürücü", "Strateji"];
const SKILL_LEVELS = ["Başlangıç", "Orta", "İleri", "Fark etmez"];
const DEAL_TEMPLATES = [
  { category: "HARDWARE", title: "{item} kampanyada", items: ["Samsung 990 Pro 2 TB NVMe SSD", "Corsair Vengeance 32 GB DDR5", "Logitech G Pro X Superlight 2", "Kingston NV3 1 TB SSD", "MSI MAG 27 inç 165 Hz monitör", "HyperX Cloud III kulaklık"], price: [1500, 9000], source: ["Hepsiburada", "Trendyol", "Amazon Türkiye", "Vatan Bilgisayar", "İtopya"] },
  { category: "GAMES", title: "{item} %{pct} indirimde", items: ["{game}"], price: [150, 1800], source: ["Steam", "Epic Games Store", "GOG", "PlayStation Store"] },
  { category: "SOFTWARE", title: "{item} yıllık abonelik fırsatı", items: ["Bulut yedekleme", "VPN", "Video düzenleme yazılımı", "Ofis paketi"], price: [300, 2500], source: ["Resmî site", "Amazon Türkiye"] },
  { category: "PHONES_TABLETS", title: "{item} indirimde", items: ["Oyun telefonu soğutucu", "Tablet için oyun kumandası", "Hızlı şarj adaptörü 65 W"], price: [250, 2500], source: ["Trendyol", "Hepsiburada"] },
];
const DEAL_SOURCE_URL = {
  Hepsiburada: "https://www.hepsiburada.com/", Trendyol: "https://www.trendyol.com/", "Amazon Türkiye": "https://www.amazon.com.tr/",
  "Vatan Bilgisayar": "https://www.vatanbilgisayar.com/", İtopya: "https://www.itopya.com/", Steam: "https://store.steampowered.com/",
  "Epic Games Store": "https://store.epicgames.com/", GOG: "https://www.gog.com/", "PlayStation Store": "https://store.playstation.com/", "Resmî site": "https://www.example.com/",
};
const DEAL_COMMENTS = ["Fiyat gerçekten iyi, aldım.", "Kargo süresi ne kadar?", "Geçen ay daha ucuzdu.", "Stokta kalmamış gibi görünüyor.", "Paylaşım için teşekkürler!", "Kupon kodu çalışıyor mu?", "Bu fiyata kaçmaz.", "Garanti durumu nasıl?"];
const HW_REVIEWS = {
  CPU: ["Oyunlarda sıcaklığı kontrol altında tutmak için iyi bir soğutucu şart, onun dışında performansı çok iyi.", "Fiyat performans açısından şu an alınabilecek en mantıklı işlemcilerden biri.", "Yayın yaparken bile oyunlarda takılma yaşamadım."],
  GPU: ["1440p'de yüksek ayarlarda rahatça oynatıyor, fan sesi de makul.", "Kart biraz büyük, kasa ölçünüzü kontrol edin. Performansından memnunum.", "Sürücü güncellemelerinden sonra daha da iyi oldu."],
  RAM: ["XMP profilini açınca sorunsuz çalıştı.", "RGB yazılımı biraz hantal ama bellek sorunsuz.", "Fiyatına göre iyi zamanlamalar sunuyor."],
  MOTHERBOARD: ["BIOS arayüzü sade, kurulum kolaydı.", "M.2 yuvalarının yerleşimi pratik, kablo yönetimi rahat.", "Wi-Fi bağlantısı stabil, sürücüler sorunsuz."],
  STORAGE: ["Oyun yükleme süreleri gözle görülür kısaldı.", "Sıcaklıkları beklediğimden düşük.", "Uzun süreli yazmalarda bile hız düşüşü fark etmedim."],
};
const NEWS_ITEMS = [
  { title: "{game} için büyük güncelleme yayımlandı", summary: "Yeni güncelleme performans iyileştirmeleri, hata düzeltmeleri ve oyuncu topluluğundan gelen isteklere yönelik değişiklikler içeriyor.", body: "Geliştirici ekip, {game} için kapsamlı bir güncelleme yayımladı. Yama notlarına göre güncellemede yükleme süreleri kısaltıldı, bazı bölgelerde yaşanan kare hızı düşüşleri giderildi ve kullanıcı arayüzünde çeşitli düzenlemeler yapıldı.\n\nOyuncuların uzun süredir talep ettiği bazı erişilebilirlik seçenekleri de güncellemeyle birlikte oyuna eklendi.", topics: ["UPDATE"] },
  { title: "{game} kış indiriminde", summary: "Popüler oyun sınırlı bir süre için indirimli fiyatla satışta.", body: "{game}, kış indirimleri kapsamında dijital mağazalarda indirimli fiyatla satışa sunuldu. Kampanya ay sonuna kadar sürecek.\n\nOyunu henüz denemeyenler için iyi bir fırsat olabilir.", topics: ["CAMPAIGN"] },
  { title: "{game} topluluk turnuvası duyuruldu", summary: "Topluluk tarafından düzenlenecek turnuvanın kayıtları açıldı.", body: "{game} oyuncularının katılabileceği topluluk turnuvasının kayıtları açıldı. Turnuva çevrim içi olarak oynanacak ve finaller canlı yayınlanacak.\n\nKatılım ücretsiz; takımların kayıt sırasında yedek oyuncu bildirmesi gerekiyor.", topics: ["ESPORTS", "EVENT"] },
  { title: "{game} için yeni başlayanlara rehber", summary: "Oyuna yeni başlayanlar için temel ipuçları ve dikkat edilmesi gerekenler.", body: "{game} ilk bakışta karmaşık görünebilir. Bu rehberde temel mekanikleri, ilk saatlerde yapılması gerekenleri ve sık yapılan hataları derledik.\n\nKaynakları dikkatli kullanın, yan görevleri ihmal etmeyin ve ayarlardan zorluk seviyesini kendinize göre düzenleyin.", topics: ["GUIDE"] },
  { title: "{game} yeni içerik paketiyle genişliyor", summary: "Yeni bölgeler, görevler ve ekipmanlar içeren içerik paketi yolda.", body: "Geliştirici ekip, {game} için yeni bir içerik paketi üzerinde çalıştığını açıkladı. Pakette yeni bölgeler, hikâye görevleri ve ekipmanlar yer alacak.\n\nÇıkış tarihi henüz netleşmedi.", topics: ["RELEASE"] },
];
const HARDWARE_NEWS = [
  { title: "Ekran kartı fiyatlarında yıl sonu hareketliliği", summary: "Yıl sonu kampanyalarıyla birlikte orta segment ekran kartlarında fiyatlar düştü.", body: "Yıl sonu kampanyaları ile birlikte orta segment ekran kartlarında belirgin fiyat düşüşleri görülüyor. Özellikle 1440p çözünürlük hedefleyen kartlar daha erişilebilir hâle geldi.\n\nUzmanlar, alım öncesi güç kaynağı ve kasa uyumluluğunun kontrol edilmesini öneriyor.", topics: ["HARDWARE"] },
  { title: "DDR5 bellekler yaygınlaşıyor", summary: "Yeni platformlarla birlikte DDR5 bellek fiyatları makul seviyelere geriledi.", body: "Yeni nesil işlemci platformlarıyla DDR5 bellek kullanımı hızla yaygınlaşıyor. Fiyatların düşmesiyle birlikte oyuncular için geçiş daha mantıklı hâle geldi.\n\nOyun performansında farkın oyuna ve çözünürlüğe göre değiştiğini unutmamak gerekiyor.", topics: ["HARDWARE"] },
];
const ANNOUNCEMENTS = [
  { title: "LTZ yılbaşı turnuvası kayıtları açıldı", summary: "Yılbaşı haftasında düzenlenecek topluluk turnuvasına kayıtlar başladı.", body: "Yılbaşı haftasında düzenlenecek topluluk turnuvamızın kayıtları açıldı. Etkinlik sayfasından katılım durumunuzu belirleyebilirsiniz.\n\nKurallar ve eşleşmeler turnuvadan önce duyurulacak.", topics: ["EVENT", "COMMUNITY"] },
  { title: "Topluluk kuralları güncellendi", summary: "Forum ve mesajlaşma için topluluk kurallarında düzenleme yapıldı.", body: "Topluluğumuzun daha keyifli bir yer olması için kurallarda bazı düzenlemeler yaptık. Spoiler etiketleri, reklam içerikleri ve kişisel bilgi paylaşımı ile ilgili maddeler netleştirildi.\n\nKuralları ihlal eden içerikleri raporla butonu ile bildirebilirsiniz.", topics: ["COMMUNITY"] },
  { title: "Takım arkadaşı bulma özelliği yenilendi", summary: "LFP ilanlarına rol ve oynama saati alanları eklendi.", body: "Takım arkadaşı arama ilanlarında artık aradığınız rolleri ve oynama saatlerini belirtebilirsiniz. İlanlar en fazla yedi gün yayında kalıyor.\n\nGeri bildirimlerinizi forumdaki ilgili başlıkta paylaşabilirsiniz.", topics: ["COMMUNITY"] },
];
const USER_CONTENT = [
  { title: "{game} hakkında düşüncelerim", summary: "Oyunu bitirdikten sonra aklımda kalanlar.", body: "{game} oyununu geçen hafta bitirdim. Hikâye anlatımı ve karakterler beklediğimden çok daha iyiydi; bazı yan görevler ana hikâyeden bile daha akılda kalıcı.\n\nOynanış tarafında ise ortalara doğru tekrar eden görevler biraz yordu. Yine de türü sevenlere gönül rahatlığıyla öneririm." },
  { title: "Bütçe dostu oyun bilgisayarı toplama notlarım", summary: "Sınırlı bütçeyle 1080p oyun sistemi toplarken öğrendiklerim.", body: "Bütçemi en çok ekran kartına ayırdım, işlemcide bir alt modelle yetindim. Güç kaynağında tasarruf yapmamak gerektiğini acı bir tecrübeyle öğrendim.\n\nSonuç olarak çoğu oyunda yüksek ayarlarda 60 FPS üzerini görebiliyorum." },
  { title: "Bu yıl oynadığım en iyi beş oyun", summary: "Yıl sonu kişisel listem.", body: "Bu yıl çok sayıda oyun denedim; listeyi hazırlarken en çok aklımda kalan ve tekrar oynamak istediğim oyunları seçtim.\n\nListede hem büyük yapımlar hem de küçük bağımsız oyunlar var. Siz de kendi listenizi yorumlarda paylaşın." },
];
const EVENT_TEMPLATES = [
  { type: "TOURNAMENT", title: "{game} Topluluk Turnuvası", description: "Beşli takımlar hâlinde oynanacak eleme usulü turnuva. Kayıt olan takımlar maçtan 30 dakika önce hazır olmalıdır.", capacity: 40, hours: 4 },
  { type: "GAME_NIGHT", title: "{game} Oyun Gecesi", description: "Rahat bir akşam: birlikte oynuyor, sohbet ediyoruz. Her seviyeden oyuncu katılabilir.", capacity: 20, hours: 3 },
  { type: "COMMUNITY", title: "Yıl Sonu Topluluk Buluşması", description: "Yılın oyunlarını konuşuyor, topluluk ödüllerini dağıtıyoruz. Çevrim içi sesli kanalda buluşuyoruz.", capacity: null, hours: 2 },
  { type: "POLL", title: "Gelecek ayın oyun gecesi oylaması", description: "Bir sonraki oyun gecesinde hangi oyunu oynayacağımızı birlikte seçelim.", capacity: null, hours: 72 },
  { type: "OTHER", title: "Yeni Başlayanlar İçin Soru-Cevap", description: "Platformu ve topluluk kurallarını yeni üyelere anlatıyoruz, sorularınızı yanıtlıyoruz.", capacity: 50, hours: 1 },
];
const PERIPHERALS = {
  MONITOR: [["MSI", "MAG 274QRF-QD"], ["LG", "27GP850-B"], ["Samsung", "Odyssey G5 27"], ["ASUS", "TUF Gaming VG249Q1A"], ["Dell", "G2724D"]],
  KEYBOARD: [["Logitech", "G Pro X TKL"], ["Razer", "BlackWidow V4"], ["SteelSeries", "Apex 7"], ["HyperX", "Alloy Origins Core"], ["Rampage", "KB-R101"]],
  MOUSE: [["Logitech", "G502 X"], ["Razer", "DeathAdder V3"], ["SteelSeries", "Rival 3"], ["Zowie", "EC2-C"], ["Logitech", "G Pro X Superlight 2"]],
  HEADSET: [["HyperX", "Cloud III"], ["SteelSeries", "Arctis Nova 7"], ["Logitech", "G733"], ["Razer", "BlackShark V2"], ["Sony", "INZONE H5"]],
  PSU: [["Corsair", "RM750e", 750], ["Seasonic", "Focus GX-850", 850], ["be quiet!", "Pure Power 12 M 650W", 650], ["MSI", "MAG A650BN", 650]],
  COOLING: [["DeepCool", "AK620"], ["Noctua", "NH-D15"], ["Arctic", "Liquid Freezer III 240"], ["Thermalright", "Peerless Assassin 120 SE"]],
};
const PROFILE_NAMES = ["Ana Bilgisayarım", "Oyun Kasası", "Masaüstü", "İş ve Oyun", "Laptop", "Yayın Bilgisayarı"];

// ---------- veri modeli ----------

export function buildDataset(ref, seed = SEED) {
  const rng = rngFrom(seed);
  const sql = {};
  const add = (db, text) => {
    if (!text) return;
    (sql[db] ||= []).push(text);
  };
  const between = (from, to) => from + rng.next() * Math.max(0, to - from);
  const roleId = Object.fromEntries(ref.roles.map((r) => [r.code, r.id]));
  const mains = ref.games.filter((g) => g.game_type === "MAIN_GAME");
  const famous = /Baldur|Cyberpunk|ELDEN|Red Dead|God of War|Terraria|Borderlands|Spider-Man|DOOM|Far Cry|Torchlight|Mad Max|Dishonored|Quake|Mount & Blade/i;
  const gameWeight = (g) => (famous.test(g.title) ? 6 : 1);
  const genreFamily = (g) => {
    const genres = g.genres || [];
    for (const fam of ["rpg", "shooter", "strategy", "racing", "survival", "adventure", "action", "indie"]) {
      if (genres.some((x) => x.includes(fam) || (fam === "rpg" && x.includes("role-playing")))) return fam;
    }
    return "generic";
  };

  // ----- hesaplar -----
  const usedNames = new Set();
  const users = [];
  const makeUser = (kind, index) => {
    let first, last, username;
    do {
      first = rng.pick(FIRST_NAMES);
      last = rng.pick(LAST_NAMES);
      const style = rng.int(0, 3);
      const f = asciiSlug(first).replaceAll("-", "");
      const l = asciiSlug(last).replaceAll("-", "");
      username =
        style === 0 ? `${f}_${l}` : style === 1 ? `${f}${l}${rng.int(1, 99)}` : style === 2 ? `${rng.pick(HANDLE_WORDS)}_${f}` : `${f}${rng.pick(HANDLE_WORDS)}`;
      username = username.slice(0, 20);
    } while (usedNames.has(username) || username.length < 3);
    usedNames.add(username);
    const createdAt = kind === "player" ? between(ANCHOR - 420 * DAY, ANCHOR - 3 * DAY) : between(ANCHOR - 560 * DAY, ANCHOR - 450 * DAY);
    return {
      id: rng.uuid(),
      kind,
      index,
      username,
      email: `${username}@${MOCK_DOMAIN}`,
      displayName: rng.chance(0.55) ? `${first} ${last}` : rng.chance(0.5) ? `${first} ${last[0]}.` : `${username.replace(/_/g, " ")}`.slice(0, 32),
      createdAt,
      status: "ACTIVE",
      roles: ["PLAYER"],
    };
  };
  const staff = [
    ...Array.from({ length: 1 }, (_, i) => ({ ...makeUser("staff", i), roles: ["PLAYER", "ADMIN"] })),
    ...Array.from({ length: 2 }, (_, i) => ({ ...makeUser("staff", i), roles: ["PLAYER", "MODERATOR"] })),
    ...Array.from({ length: 4 }, (_, i) => ({ ...makeUser("staff", i), roles: ["PLAYER", "CONTENT_CREATOR"] })),
  ];
  const players = Array.from({ length: 150 }, (_, i) => makeUser("player", i));
  // Doğrulanmamış hesap üretilmez: auth 24 saat sonra onları anonimleştirir, döküm her açılışta eksilirdi.
  players.slice(-3).forEach((u) => {
    u.status = "SUSPENDED";
    u.suspendedUntil = ANCHOR + rng.int(5, 25) * DAY;
    u.suspendedAt = ANCHOR - rng.int(1, 6) * DAY;
  });
  users.push(...staff, ...players);
  const admin = staff[0];
  const moderators = staff.filter((u) => u.roles.includes("MODERATOR"));
  const creators = staff.filter((u) => u.roles.includes("CONTENT_CREATOR"));
  const active = users.filter((u) => u.status === "ACTIVE");
  const visibleUsers = users.filter((u) => u.status !== "PENDING_VERIFICATION");
  const since = (u, minDays = 0) => u.createdAt + minDays * DAY;
  const after = (...times) => Math.max(...times);

  // auth_db
  const accounts = users.map((u) => {
    const verified = u.status !== "PENDING_VERIFICATION";
    const statusChanged = u.status === "SUSPENDED" ? u.suspendedAt : verified ? u.createdAt + rng.int(2, 30) * MIN : u.createdAt;
    u.verifiedAt = verified ? u.createdAt + rng.int(2, 30) * MIN : null;
    return {
      id: u.id, email: u.email, email_normalized: u.email, username: u.username, username_normalized: u.username,
      password_hash: null, status: u.status, email_verified_at: u.verifiedAt && ts(u.verifiedAt), token_version: 0,
      created_at: ts(u.createdAt), updated_at: ts(statusChanged), version: 0, suspended_until: u.suspendedUntil ? ts(u.suspendedUntil) : null,
      registration_method: "PASSWORD", status_changed_at: ts(statusChanged),
    };
  });
  add("auth_db", insertSql("accounts", Object.keys(accounts[0]), accounts));
  const accountRoles = [];
  const roleHistory = [];
  const statusHistory = [];
  for (const u of users) {
    for (const code of u.roles) {
      const staffRole = code !== "PLAYER";
      const at = staffRole ? u.createdAt + rng.int(1, 20) * DAY : u.createdAt;
      const actor = staffRole && u !== admin ? admin.id : u.id;
      accountRoles.push({ account_id: u.id, role_id: roleId[code], granted_by: staffRole && u !== admin ? admin.id : null, granted_at: ts(at) });
      roleHistory.push({ id: rng.uuid(), account_id: u.id, role_code: code, action: "GRANT", reason: staffRole ? "Ekip rolü atandı" : "Kayıt", actor_id: actor, created_at: ts(at) });
    }
    if (u.verifiedAt) {
      statusHistory.push({ id: rng.uuid(), account_id: u.id, from_status: "PENDING_VERIFICATION", to_status: "ACTIVE", reason: "E-posta doğrulandı", actor_id: u.id, created_at: ts(u.verifiedAt) });
    }
    if (u.status === "SUSPENDED") {
      statusHistory.push({ id: rng.uuid(), account_id: u.id, from_status: "ACTIVE", to_status: "SUSPENDED", reason: "Topluluk kurallarının tekrarlanan ihlali", actor_id: rng.pick(moderators).id, created_at: ts(u.suspendedAt) });
    }
  }
  add("auth_db", insertSql("account_roles", Object.keys(accountRoles[0]), accountRoles));
  add("auth_db", insertSql("account_role_history", Object.keys(roleHistory[0]), roleHistory));
  add("auth_db", insertSql("account_status_history", Object.keys(statusHistory[0]), statusHistory));

  // ----- sosyal grafik -----
  const pairKey = (a, b) => (a.id < b.id ? `${a.id}|${b.id}` : `${b.id}|${a.id}`);
  const friendships = new Map();
  const friendsOf = new Map(visibleUsers.map((u) => [u.id, []]));
  const socialPool = visibleUsers;
  for (const u of socialPool) {
    const target = rng.int(2, 12);
    let guard = 0;
    while (friendsOf.get(u.id).length < target && guard++ < 60) {
      const v = rng.pick(socialPool);
      if (v === u || friendships.has(pairKey(u, v))) continue;
      if (friendsOf.get(v.id).length >= 18) continue;
      const created = between(after(since(u, 1), since(v, 1)), ANCHOR - HOUR);
      const [low, high] = u.id < v.id ? [u, v] : [v, u];
      const sender = rng.chance(0.5) ? u : v;
      friendships.set(pairKey(u, v), { low, high, created, sender, receiver: sender === u ? v : u });
      friendsOf.get(u.id).push(v);
      friendsOf.get(v.id).push(u);
    }
  }
  const areFriends = (a, b) => friendships.has(pairKey(a, b));
  const requests = [];
  for (const f of friendships.values()) {
    requests.push({ id: rng.uuid(), sender_id: f.sender.id, receiver_id: f.receiver.id, status: "ACCEPTED", created_at: ts(f.created - rng.int(5, 2000) * MIN), responded_at: ts(f.created), version: 1 });
  }
  const pendingPairs = new Set();
  const pendingRequests = [];
  for (let i = 0; i < 90; i++) {
    const a = rng.pick(active);
    const b = rng.pick(visibleUsers);
    if (a === b || areFriends(a, b) || pendingPairs.has(pairKey(a, b))) continue;
    pendingPairs.add(pairKey(a, b));
    const status = rng.weighted([["PENDING", 6], ["REJECTED", 3], ["CANCELLED", 1]], (x) => x[1])[0];
    const created = between(after(since(a, 1), since(b, 1)), ANCHOR - HOUR);
    const row = { id: rng.uuid(), sender_id: a.id, receiver_id: b.id, status, created_at: ts(created), responded_at: status === "PENDING" ? null : ts(created + rng.int(1, 48) * HOUR), version: status === "PENDING" ? 0 : 1 };
    if (row.responded_at && row.responded_at.getTime() > ANCHOR) row.responded_at = ts(ANCHOR - MIN);
    requests.push(row);
    if (status === "PENDING") pendingRequests.push({ ...row, sender: a, receiver: b });
  }
  const blocks = [];
  for (let i = 0; i < 14; i++) {
    const a = rng.pick(active);
    const b = rng.pick(visibleUsers);
    if (a === b || areFriends(a, b) || pendingPairs.has(pairKey(a, b)) || blocks.some((x) => pairKey(x.a, x.b) === pairKey(a, b))) continue;
    blocks.push({ a, b, created: between(after(since(a, 2), since(b, 2)), ANCHOR - DAY) });
  }
  const isBlocked = (a, b) => blocks.some((x) => pairKey(x.a, x.b) === pairKey(a, b));
  add("social_db", insertSql("friendships", ["user_low_id", "user_high_id", "created_at"], [...friendships.values()].map((f) => ({ user_low_id: f.low.id, user_high_id: f.high.id, created_at: ts(f.created) }))));
  add("social_db", insertSql("friend_requests", Object.keys(requests[0]), requests));
  add("social_db", insertSql("user_blocks", ["blocker_id", "blocked_id", "created_at"], blocks.map((x) => ({ blocker_id: x.a.id, blocked_id: x.b.id, created_at: ts(x.created) }))));
  add("community_db", insertSql("user_blocks", ["blocker_id", "blocked_id", "created_at"], blocks.map((x) => ({ blocker_id: x.a.id, blocked_id: x.b.id, created_at: ts(x.created) }))));
  add("user_db", insertSql("social_friendships", ["user_low_id", "user_high_id", "active", "changed_at"], [...friendships.values()].map((f) => ({ user_low_id: f.low.id, user_high_id: f.high.id, active: true, changed_at: ts(f.created) }))));
  add("user_db", insertSql("social_blocks", ["blocker_id", "blocked_id", "active", "changed_at"], blocks.map((x) => ({ blocker_id: x.a.id, blocked_id: x.b.id, active: true, changed_at: ts(x.created) }))));

  // ----- kütüphane -----
  const libraries = new Map();
  const libraryRows = [];
  for (const u of visibleUsers) {
    const count = rng.int(4, 28);
    const chosen = new Set();
    let guard = 0;
    while (chosen.size < count && guard++ < 200) {
      chosen.add(rng.chance(0.88) ? rng.weighted(mains, gameWeight) : rng.pick(ref.games));
    }
    const entries = [...chosen].map((g) => {
      const added = between(since(u, 0), ANCHOR - HOUR);
      const completed = rng.chance(0.35);
      const favorite = rng.chance(0.15);
      const updated = completed || favorite ? between(added, ANCHOR - MIN) : added;
      return { id: rng.uuid(), user_id: u.id, game_id: g.id, in_collection: true, favorite, completed, added_at: ts(added), updated_at: ts(updated), version: completed || favorite ? 1 : 0, game: g };
    });
    libraries.set(u.id, entries);
    libraryRows.push(...entries);
  }
  add("library_db", insertSql("library_entries", ["id", "user_id", "game_id", "in_collection", "favorite", "completed", "added_at", "updated_at", "version"], libraryRows));
  add("library_db", insertSql("game_snapshots", ["game_id", "title", "cover_url", "origin", "metadata_completeness", "game_type", "status", "refreshed_at", "version"],
    ref.games.map((g) => ({ game_id: g.id, title: g.title, cover_url: g.cover_url, origin: g.origin, metadata_completeness: g.metadata_completeness, game_type: g.game_type, status: "AVAILABLE", refreshed_at: ts(ANCHOR - 2 * HOUR), version: 0 }))));

  // ----- incelemeler -----
  const reviews = [];
  const ratings = [];
  const recommendations = [];
  for (const u of visibleUsers) {
    const lib = libraries.get(u.id).filter((e) => e.game.game_type === "MAIN_GAME");
    const ratedEntries = rng.sample(lib, Math.min(lib.length, rng.int(0, 8)));
    for (const [i, e] of ratedEntries.entries()) {
      const score = Math.min(10, Math.max(0.5, Math.round((rng.chance(0.75) ? 6 + rng.next() * 4 : 1 + rng.next() * 6) * 2) / 2));
      const at = between(e.added_at.getTime(), ANCHOR - MIN);
      ratings.push({ id: rng.uuid(), user_id: u.id, game_id: e.game_id, rating: score, version: 0, created_at: ts(at), updated_at: ts(at) });
      recommendations.push({ id: rng.uuid(), user_id: u.id, game_id: e.game_id, recommended: score >= 6, version: 0, created_at: ts(at), updated_at: ts(at) });
      if (i < 5 && rng.chance(0.6)) {
        const tone = score >= 7.5 ? "pos" : score >= 5 ? "mid" : "neg";
        const fam = genreFamily(e.game);
        const parts = [rng.pick(REVIEW_OPEN[tone]), ...rng.sample(REVIEW_GENRE[fam] || REVIEW_GENRE.generic, 2), ...(tone !== "pos" || rng.chance(0.4) ? [rng.pick(REVIEW_CON)] : []), rng.pick(REVIEW_CLOSE[tone])];
        const body = parts.join(" ").replaceAll("{game}", e.game.title);
        const status = rng.weighted([["VISIBLE", 95], ["HIDDEN", 3], ["DELETED", 2]], (x) => x[1])[0];
        const updated = status === "VISIBLE" ? at : at + rng.int(1, 72) * HOUR;
        reviews.push({ id: rng.uuid(), user_id: u.id, game_id: e.game_id, body: status === "DELETED" ? null : body, status, version: status === "VISIBLE" ? 0 : 1, created_at: ts(at), updated_at: ts(Math.min(updated, ANCHOR - MIN)), deleted_at: status === "DELETED" ? ts(Math.min(updated, ANCHOR - MIN)) : null, user: u });
      }
    }
  }
  const reviewLikes = [];
  for (const r of reviews.filter((x) => x.status === "VISIBLE")) {
    for (const liker of rng.sample(active, rng.int(0, 9))) {
      if (liker.id === r.user_id) continue;
      reviewLikes.push({ review_id: r.id, user_id: liker.id, created_at: ts(between(r.created_at.getTime(), ANCHOR - MIN)), version: 0 });
    }
  }
  const reviewReports = [];
  const reviewMod = [];
  for (const r of reviews.filter((x) => x.status === "HIDDEN")) {
    const reporter = rng.pick(active.filter((x) => x.id !== r.user_id));
    const closedAt = r.updated_at;
    reviewReports.push({ id: rng.uuid(), review_id: r.id, reporter_id: reporter.id, reason: "SPOILER", detail: "Hikâyenin sonunu uyarı olmadan anlatıyor.", status: "REVIEWED", version: 1, created_at: ts(closedAt.getTime() - 3 * HOUR), updated_at: closedAt, closed_at: closedAt, closed_by: moderators[0].id });
    reviewMod.push({ id: rng.uuid(), review_id: r.id, actor_id: moderators[0].id, action: "HIDE", reason: "Spoiler içeriği", review_version: 1, created_at: closedAt });
  }
  for (const r of rng.sample(reviews.filter((x) => x.status === "VISIBLE"), 3)) {
    const reporter = rng.pick(active.filter((x) => x.id !== r.user_id));
    const at = between(r.created_at.getTime(), ANCHOR - MIN);
    reviewReports.push({ id: rng.uuid(), review_id: r.id, reporter_id: reporter.id, reason: "OFF_TOPIC", detail: null, status: "RECEIVED", version: 0, created_at: ts(at), updated_at: ts(at), closed_at: null, closed_by: null });
  }
  const reviewCols = ["id", "user_id", "game_id", "body", "status", "version", "created_at", "updated_at", "deleted_at"];
  add("review_db", insertSql("reviews", reviewCols, reviews));
  add("review_db", insertSql("game_ratings", Object.keys(ratings[0]), ratings));
  add("review_db", insertSql("game_recommendations", Object.keys(recommendations[0]), recommendations));
  add("review_db", insertSql("review_likes", ["review_id", "user_id", "created_at", "version"], reviewLikes));
  add("review_db", insertSql("review_reports", Object.keys(reviewReports[0]), reviewReports));
  add("review_db", insertSql("review_moderation_actions", Object.keys(reviewMod[0] || { id: 0 }), reviewMod));

  // ----- user_db -----
  const profiles = [];
  const privacy = [];
  const prefs = [];
  const consents = [];
  const counters = [];
  for (const u of users) {
    const pending = u.status === "PENDING_VERIFICATION";
    const onboarded = !pending && rng.chance(0.85);
    const profileUpdated = onboarded ? u.verifiedAt + rng.int(3, 40) * MIN : u.createdAt;
    const display = onboarded ? u.displayName : null;
    profiles.push({
      user_id: u.id, username_snapshot: u.username, username_normalized: u.username, display_name: display,
      bio: onboarded ? rng.pick(BIOS) || null : null,
      player_types: onboarded ? rng.sample(PLAYER_TYPES, rng.int(1, 4)) : [],
      favorite_genres: onboarded ? rng.sample(GENRE_CODES, rng.int(2, 6)) : [],
      favorite_platforms: onboarded ? rng.sample(PLATFORM_CODES, rng.int(1, 4)) : [],
      country: onboarded ? rng.weighted(COUNTRIES, (x) => x[1])[0] : null,
      account_status: u.status, status_changed_at: ts(u.status === "SUSPENDED" ? u.suspendedAt : u.verifiedAt || u.createdAt),
      onboarding_completed_at: onboarded ? ts(profileUpdated) : null, created_at: ts(u.createdAt), updated_at: ts(u.status === "SUSPENDED" ? u.suspendedAt : profileUpdated),
      version: onboarded ? 1 : 0, display_name_normalized: display ? normalizeDisplayName(display) : null, member_since: ts(u.createdAt),
    });
    const vis = () => rng.weighted([["PUBLIC", 6], ["FRIENDS", 3], ["PRIVATE", 1]], (x) => x[1])[0];
    privacy.push({ user_id: u.id, friends_visibility: vis(), library_visibility: vis(), hardware_visibility: vis(), performance_visibility: vis(), guest_profile_access: rng.chance(0.7) ? "BASIC" : "DETAILED", updated_at: ts(profileUpdated), version: 0 });
    prefs.push({ user_id: u.id, locale: rng.chance(0.88) ? "tr" : "en", theme: rng.weighted([["DARK", 6], ["SYSTEM", 3], ["LIGHT", 1]], (x) => x[1])[0], reduced_motion: rng.chance(0.08), compact_layout: rng.chance(0.15), updated_at: ts(profileUpdated), version: 0 });
    consents.push({ user_id: u.id, recommendation_granted: onboarded && rng.chance(0.7), recommendation_changed_at: ts(profileUpdated), updated_at: ts(profileUpdated), version: 0 });
    const lib = libraries.get(u.id) || [];
    const visibleReviews = reviews.filter((r) => r.user_id === u.id && r.status === "VISIBLE");
    const libChanged = lib.length ? Math.max(...lib.map((e) => e.updated_at.getTime())) : null;
    const revChanged = reviews.filter((r) => r.user_id === u.id).map((r) => r.updated_at.getTime());
    counters.push({
      user_id: u.id, library_collection_count: lib.length, library_completed_count: lib.filter((e) => e.completed).length, library_favorite_count: lib.filter((e) => e.favorite).length,
      library_changed_at: libChanged ? ts(libChanged) : null, review_count: visibleReviews.length, review_changed_at: revChanged.length ? ts(Math.max(...revChanged)) : null,
    });
  }
  add("user_db", insertSql("user_profiles", Object.keys(profiles[0]), profiles));
  add("user_db", insertSql("privacy_settings", Object.keys(privacy[0]), privacy));
  add("user_db", insertSql("user_preferences", Object.keys(prefs[0]), prefs));
  add("user_db", insertSql("user_consents", Object.keys(consents[0]), consents));
  add("user_db", insertSql("profile_counters", Object.keys(counters[0]), counters));

  // ----- mesajlaşma -----
  const conversations = [];
  const members = [];
  const messages = [];
  const reactions = [];
  const notifications = [];
  const notify = (row) => notifications.push({ id: rng.uuid(), source_event_id: rng.uuid(), read_at: null, ...row, updated_at: row.updated_at || row.created_at });
  const usedClientIds = new Set();
  const clientId = () => {
    let id;
    do id = `seed-${rng.hex(24)}`;
    while (usedClientIds.has(id));
    usedClientIds.add(id);
    return id;
  };
  const friendPairs = rng.sample([...friendships.values()].filter((f) => f.low.status === "ACTIVE" && f.high.status === "ACTIVE"), 85);
  for (const f of friendPairs) {
    const convId = rng.uuid();
    const script = rng.pick(CHAT_SCRIPTS);
    const start = between(f.created, ANCHOR - 2 * HOUR);
    let t = start;
    const first = rng.chance(0.5) ? f.low : f.high;
    const second = first === f.low ? f.high : f.low;
    const convMessages = script.map((body, i) => {
      t += rng.int(1, 40) * MIN;
      return { id: rng.uuid(), conversation_id: convId, seq: i + 1, sender_id: (i % 2 ? second : first).id, client_message_id: clientId(), type: "TEXT", body, created_at: ts(Math.min(t, ANCHOR - MIN)), forward_count: 0 };
    });
    const last = convMessages[convMessages.length - 1];
    conversations.push({ id: convId, type: "DIRECT", title: null, direct_key: `${f.low.id}:${f.high.id}`, created_by: first.id, created_at: convMessages[0].created_at, version: convMessages.length, last_message_seq: convMessages.length, last_activity_at: last.created_at });
    for (const m of [first, second]) {
      const isLastSender = m.id === last.sender_id;
      const read = isLastSender || rng.chance(0.6) ? convMessages.length : convMessages.length - 1;
      members.push({ conversation_id: convId, user_id: m.id, role: "MEMBER", joined_at: convMessages[0].created_at, visible_from_seq: 1, last_read_seq: read });
      if (read < convMessages.length) {
        notify({ user_id: m.id, type: "MESSAGE", title_key: "notification.message", params: json({ conversationType: "DIRECT", count: convMessages.length - read }), target_type: "CONVERSATION", target_id: convId, actor_id: last.sender_id, created_at: last.created_at });
      }
    }
    if (rng.chance(0.4)) {
      const m = rng.pick(convMessages.slice(0, -1));
      const reactor = m.sender_id === first.id ? second : first;
      reactions.push({ message_id: m.id, user_id: reactor.id, emoji: rng.pick(EMOJIS), reacted_at: ts(m.created_at.getTime() + rng.int(1, 30) * MIN) });
    }
    messages.push(...convMessages);
  }
  for (const title of GROUP_TITLES) {
    const owner = rng.pick(active.filter((u) => friendsOf.get(u.id).length >= 4));
    const crew = [owner, ...rng.sample(friendsOf.get(owner.id).filter((u) => u.status === "ACTIVE"), rng.int(2, 6))];
    const convId = rng.uuid();
    const start = between(after(...crew.map((u) => since(u, 2))), ANCHOR - 3 * DAY);
    let t = start;
    const count = rng.int(8, 22);
    const convMessages = Array.from({ length: count }, (_, i) => {
      t += rng.int(2, 300) * MIN;
      const sender = i === 0 ? owner : rng.pick(crew);
      return { id: rng.uuid(), conversation_id: convId, seq: i + 1, sender_id: sender.id, client_message_id: clientId(), type: "TEXT", body: i === 0 ? `${title} grubuna hoş geldiniz! Buradan planlama yapacağız.` : rng.pick(GROUP_LINES), created_at: ts(Math.min(t, ANCHOR - MIN)), forward_count: 0 };
    });
    const last = convMessages[count - 1];
    conversations.push({ id: convId, type: "GROUP", title, direct_key: null, created_by: owner.id, created_at: ts(start), version: count + crew.length, last_message_seq: count, last_activity_at: last.created_at });
    crew.forEach((u, i) => {
      const read = u.id === last.sender_id ? count : rng.int(Math.max(1, count - 6), count);
      members.push({ conversation_id: convId, user_id: u.id, role: i === 0 ? "OWNER" : i === 1 ? "ADMIN" : "MEMBER", joined_at: ts(start), visible_from_seq: 1, last_read_seq: read });
      if (read < count) {
        notify({ user_id: u.id, type: "MESSAGE", title_key: "notification.message", params: json({ conversationType: "GROUP", count: count - read }), target_type: "CONVERSATION", target_id: convId, actor_id: last.sender_id, created_at: last.created_at });
      }
    });
    for (const m of rng.sample(convMessages, 3)) {
      const reactor = rng.pick(crew.filter((u) => u.id !== m.sender_id));
      reactions.push({ message_id: m.id, user_id: reactor.id, emoji: rng.pick(EMOJIS), reacted_at: ts(Math.min(m.created_at.getTime() + rng.int(1, 60) * MIN, ANCHOR - MIN)) });
    }
    messages.push(...convMessages);
  }
  add("messaging_db", insertSql("conversations", Object.keys(conversations[0]), conversations));
  add("messaging_db", insertSql("conversation_members", ["conversation_id", "user_id", "role", "joined_at", "visible_from_seq", "last_read_seq"], members));
  add("messaging_db", insertSql("messages", ["id", "conversation_id", "seq", "sender_id", "client_message_id", "type", "body", "created_at", "forward_count"], messages));
  add("messaging_db", insertSql("message_reactions", ["message_id", "user_id", "emoji", "reacted_at"], reactions));

  // ----- arkadaşlık bildirimleri -----
  for (const r of pendingRequests) {
    if (r.receiver.status !== "ACTIVE") continue;
    notify({ user_id: r.receiver_id, type: "FRIEND_REQUEST", title_key: "notification.friendRequest", params: json({ count: 1 }), target_type: "USER", target_id: r.sender_id, actor_id: r.sender_id, created_at: r.created_at });
  }
  for (const f of [...friendships.values()].filter((x) => x.created > ANCHOR - 30 * DAY)) {
    notify({ user_id: f.sender.id, type: "FRIEND_REQUEST_ACCEPTED", title_key: "notification.friendRequestAccepted", params: json({ count: 1 }), target_type: "USER", target_id: f.receiver.id, actor_id: f.receiver.id, created_at: ts(f.created), read_at: rng.chance(0.6) ? ts(Math.min(f.created + rng.int(1, 48) * HOUR, ANCHOR - MIN)) : null });
  }

  // ----- LFP -----
  const lfpListings = [];
  const lfpRoles = [];
  const lfpGames = mains.filter((g) => (g.genres || []).some((x) => /shooter|action|survival|strategy|racing|role-playing|rpg|sports|fighting|multiplayer|massively/.test(x)));
  for (let i = 0; i < 42; i++) {
    const owner = rng.pick(active);
    const game = rng.weighted(lfpGames.length ? lfpGames : mains, gameWeight);
    const created = between(Math.max(since(owner, 1), ANCHOR - 21 * DAY), ANCHOR - 30 * MIN);
    const ttl = rng.pick([24, 48, 72, 168]) * HOUR;
    const expires = created + ttl;
    let status = expires < ANCHOR ? "EXPIRED" : "OPEN";
    let closedAt = null;
    if (status === "OPEN" && rng.chance(0.15)) {
      status = "CLOSED";
      closedAt = between(created + 10 * MIN, ANCHOR - MIN);
    } else if (status === "EXPIRED" && rng.chance(0.3)) {
      status = "CLOSED";
      closedAt = between(created + 10 * MIN, expires - MIN);
    }
    const startDay = new Date(created + rng.int(0, 2) * DAY);
    startDay.setUTCHours(rng.pick([16, 17, 18, 19]), rng.pick([0, 30]), 0, 0);
    const playStart = rng.chance(0.8) ? Math.max(startDay.getTime(), created + 30 * MIN) : null;
    const id = rng.uuid();
    lfpListings.push({
      id, owner_id: owner.id, game_id: game.id, game_title_snapshot: game.title, platform: rng.weighted([["PC", 7], ["PLAYSTATION", 2], ["XBOX", 1]], (x) => x[1])[0],
      skill_level: rng.pick(SKILL_LEVELS), players_needed: rng.int(1, 4), play_time_start: playStart ? ts(playStart) : null, play_time_end: playStart ? ts(playStart + rng.int(2, 5) * HOUR) : null,
      mic_required: rng.chance(0.6), description: rng.pick(LFP_DESCRIPTIONS), status, expires_at: ts(expires), created_at: ts(created), updated_at: ts(closedAt || created), closed_at: closedAt ? ts(closedAt) : null, version: closedAt ? 1 : 0,
    });
    rng.sample(LFP_ROLES, rng.int(0, 3)).forEach((role, position) => lfpRoles.push({ listing_id: id, position, role }));
  }
  add("lfp_db", insertSql("lfp_listings", Object.keys(lfpListings[0]), lfpListings));
  add("lfp_db", insertSql("lfp_listing_roles", ["listing_id", "position", "role"], lfpRoles));

  // ----- topluluk -----
  const forums = [];
  const forumGames = rng.sample(mains.filter((g) => famous.test(g.title)), 12).concat(rng.sample(mains.filter((g) => !famous.test(g.title)), 4));
  const usedSlugs = new Set();
  for (const g of forumGames) {
    let slug = asciiSlug(g.title).slice(0, 70).replace(/-+$/, "");
    if (slug.length < 3 || usedSlugs.has(slug)) slug = `${slug}-forum`.replace(/^-/, "");
    usedSlugs.add(slug);
    const at = between(ANCHOR - 400 * DAY, ANCHOR - 300 * DAY);
    forums.push({ id: rng.uuid(), game_id: g.id, slug, title: g.title.slice(0, 120), description: `${g.title} oyuncuları için tartışma, rehber ve soru-cevap alanı.`, status: "VISIBLE", created_by: rng.pick([admin, ...moderators]).id, created_at: ts(at), updated_at: ts(at), version: 0, game: g });
  }
  for (const f of GENERAL_FORUMS) {
    const at = between(ANCHOR - 440 * DAY, ANCHOR - 420 * DAY);
    forums.push({ id: rng.uuid(), game_id: null, slug: f.slug, title: f.title, description: f.description, status: "VISIBLE", created_by: admin.id, created_at: ts(at), updated_at: ts(at), version: 0, game: null });
  }
  const forumFollows = [];
  for (const f of forums) {
    for (const u of rng.sample(visibleUsers, rng.int(5, 40))) forumFollows.push({ forum_id: f.id, user_id: u.id, created_at: ts(between(after(f.created_at.getTime(), u.createdAt), ANCHOR - MIN)) });
  }
  const posts = [];
  const postFor = (author, base) => {
    const at = base.at ?? between(since(author, 1), ANCHOR - 30 * MIN);
    const post = { id: rng.uuid(), author_id: author.id, game_id: null, body: null, status: "VISIBLE", created_at: ts(at), updated_at: ts(at), deleted_at: null, version: 0, category: "GENERAL", like_count: 0, comment_count: 0, forum_id: null, repost_of_id: null, content_type: null, title: null, downvote_count: 0, repost_count: 0, author, ...base };
    delete post.at;
    posts.push(post);
    return post;
  };
  for (const f of forums) {
    const topics = f.game ? rng.sample(FORUM_TOPICS, rng.int(2, 5)).map((t) => [t.category, t.title, t.body]) : (GENERAL_TOPICS[f.slug] || []).map(([title, body]) => [rng.pick(["GENERAL", "QUESTION"]), title, body]);
    for (const [category, title, body] of topics) {
      const author = rng.pick(active);
      postFor(author, { forum_id: f.id, game_id: f.game?.id ?? null, category, title: title.replaceAll("{game}", f.game?.title ?? "").slice(0, 120), body: body.replaceAll("{game}", f.game?.title ?? ""), at: between(after(since(author, 1), f.created_at.getTime()), ANCHOR - HOUR) });
    }
  }
  for (let i = 0; i < 70; i++) {
    const author = rng.pick(active);
    const lib = libraries.get(author.id);
    const game = lib.length && rng.chance(0.8) ? rng.pick(lib).game : null;
    const text = rng.pick(FEED_POSTS).replaceAll("{game}", game?.title ?? "yeni oyunum");
    postFor(author, { game_id: game?.id ?? null, body: text, category: rng.chance(0.15) ? "SCREENSHOT" : "GENERAL" });
  }
  for (const [type, items] of Object.entries(CONTENT_TYPE_POSTS)) {
    for (let i = 0; i < 4; i++) {
      const author = rng.pick(active);
      const game = rng.weighted(mains, gameWeight);
      const [title, body] = rng.pick(items);
      postFor(author, { game_id: game.id, content_type: type, title: title.replaceAll("{game}", game.title).slice(0, 120), body: body.replaceAll("{game}", game.title), category: type === "GUIDES" ? "GUIDE" : "GENERAL" });
    }
  }
  const originals = posts.filter((p) => !p.forum_id && !p.content_type);
  const repostPairs = new Set();
  const reposts = [];
  for (let i = 0; i < 18; i++) {
    const orig = rng.pick(originals);
    const author = rng.pick(active);
    if (author.id === orig.author_id || repostPairs.has(`${author.id}|${orig.id}`)) continue;
    repostPairs.add(`${author.id}|${orig.id}`);
    reposts.push({ orig, author });
  }
  const comments = [];
  const postLikes = [];
  for (const p of posts) {
    const commenters = rng.sample(active.filter((u) => !isBlocked(u, p.author)), rng.int(0, p.forum_id ? 7 : 4));
    const top = [];
    for (const c of commenters) {
      const at = between(p.created_at.getTime(), ANCHOR - MIN);
      const row = { id: rng.uuid(), post_id: p.id, author_id: c.id, parent_comment_id: null, body: rng.pick(COMMENTS), status: "VISIBLE", created_at: ts(at), updated_at: ts(at), deleted_at: null, version: 0 };
      comments.push(row);
      top.push(row);
      if (c.id !== p.author_id && at > ANCHOR - 21 * DAY) {
        notify({ user_id: p.author_id, type: "POST_COMMENTED", title_key: "notification.postCommented", params: json({ commentId: row.id, reply: false, count: 1 }), target_type: "POST", target_id: p.id, actor_id: c.id, created_at: row.created_at, read_at: rng.chance(0.5) ? ts(Math.min(at + rng.int(1, 30) * HOUR, ANCHOR - MIN)) : null });
      }
    }
    for (const parent of top) {
      if (!rng.chance(0.3)) continue;
      const replier = rng.pick(active);
      const at = between(parent.created_at.getTime(), ANCHOR - MIN);
      comments.push({ id: rng.uuid(), post_id: p.id, author_id: replier.id, parent_comment_id: parent.id, body: rng.pick(REPLIES), status: "VISIBLE", created_at: ts(at), updated_at: ts(at), deleted_at: null, version: 0 });
    }
    p.comment_count = comments.filter((c) => c.post_id === p.id && c.status === "VISIBLE").length;
    let up = 0;
    let down = 0;
    for (const voter of rng.sample(active, rng.int(0, 22))) {
      if (voter.id === p.author_id) continue;
      const vote = rng.chance(0.88) ? "UP" : "DOWN";
      vote === "UP" ? up++ : down++;
      postLikes.push({ post_id: p.id, user_id: voter.id, created_at: ts(between(p.created_at.getTime(), ANCHOR - MIN)), vote });
    }
    p.like_count = up;
    p.downvote_count = down;
    if (up > 0 && p.created_at.getTime() > ANCHOR - 30 * DAY) {
      notify({ user_id: p.author_id, type: "POST_UPVOTED", title_key: "notification.postUpvoted", params: json({ count: up }), target_type: "POST", target_id: p.id, actor_id: null, created_at: ts(between(p.created_at.getTime(), ANCHOR - MIN)) });
    }
  }
  // Raporlar: bazıları açık, bazıları gizlenmiş (moderatör kararıyla), bazıları reddedilmiş.
  const communityReports = [];
  const communityMod = [];
  const moderationCases = [];
  const moderationActions = [];
  const adminAudit = [];
  const reportable = rng.sample(posts.filter((p) => !p.forum_id && !p.content_type), 9);
  reportable.forEach((p, i) => {
    const outcome = i < 4 ? "OPEN" : i < 7 ? "RESOLVED" : "DISMISSED";
    const reporters = rng.sample(active.filter((u) => u.id !== p.author_id), rng.int(1, 3));
    const reason = rng.pick(["SPAM", "HARASSMENT", "MISINFORMATION", "OTHER"]);
    let lastAt = 0;
    for (const r of reporters) {
      const at = between(p.created_at.getTime(), ANCHOR - 2 * HOUR);
      lastAt = Math.max(lastAt, at);
      communityReports.push({ id: rng.uuid(), target_type: "POST", target_id: p.id, target_author_id: p.author_id, reporter_id: r.id, reason, detail: reason === "OTHER" ? "Gönderi konu dışı ve yanıltıcı." : null, status: outcome, created_at: ts(at), updated_at: ts(outcome === "OPEN" ? at : Math.min(at + 2 * HOUR, ANCHOR - MIN)), version: outcome === "OPEN" ? 0 : 1 });
    }
    const caseId = rng.uuid();
    moderationCases.push({ id: caseId, source_service: "community-service", target_type: "POST", target_id: p.id, target_author_id: p.author_id, report_count: reporters.length, status: outcome, created_at: ts(lastAt - HOUR), version: outcome === "OPEN" ? 0 : 1, last_reported_at: ts(lastAt), context_id: null });
    if (outcome !== "OPEN") {
      const mod = rng.pick(moderators.filter((m) => m.id !== p.author_id));
      const decided = Math.min(lastAt + 2 * HOUR, ANCHOR - MIN);
      const action = outcome === "RESOLVED" ? "HIDE" : "DISMISS";
      const reasonText = action === "HIDE" ? "Topluluk kurallarına aykırı içerik" : "İhlal bulunmadı";
      const actionId = rng.uuid();
      moderationActions.push({ id: actionId, case_id: caseId, actor_id: mod.id, action, reason: reasonText, apply_status: "APPLIED", next_attempt_at: ts(decided), created_at: ts(decided), version: 1, failure_code: null });
      adminAudit.push({ id: rng.uuid(), actor_id: mod.id, actor_role: "MODERATOR", action, target_type: "POST", target_id: p.id, reason: reasonText, request_id: actionId, created_at: ts(decided) });
      communityMod.push({ id: rng.uuid(), actor_id: mod.id, target_type: "POST", target_id: p.id, action, reason: reasonText, created_at: ts(decided) });
      if (action === "HIDE") {
        p.status = "HIDDEN";
        p.updated_at = ts(decided);
        p.version = 1;
      }
    }
  });
  const postCols = ["id", "author_id", "game_id", "body", "status", "created_at", "updated_at", "deleted_at", "version", "category", "like_count", "comment_count", "forum_id", "repost_of_id", "content_type", "title", "downvote_count", "repost_count"];
  const repostRows = reposts.map(({ orig, author }) => {
    const at = between(after(orig.created_at.getTime(), since(author, 1)), ANCHOR - MIN);
    return { id: rng.uuid(), author_id: author.id, game_id: null, body: rng.chance(0.5) ? rng.pick(["Herkes görmeli.", "Buna katılıyorum.", "Kaydedin bunu.", "Tam benim düşüncem."]) : null, status: "VISIBLE", created_at: ts(at), updated_at: ts(at), deleted_at: null, version: 0, category: "GENERAL", like_count: 0, comment_count: 0, forum_id: null, repost_of_id: orig.id, content_type: null, title: null, downvote_count: 0, repost_count: 0 };
  });
  add("community_db", insertSql("forums", ["id", "game_id", "slug", "title", "description", "status", "created_by", "created_at", "updated_at", "version"], forums));
  add("community_db", insertSql("forum_follows", ["forum_id", "user_id", "created_at"], forumFollows));
  add("community_db", insertSql("posts", postCols, posts));
  add("community_db", insertSql("posts", postCols, repostRows));
  add("community_db", insertSql("comments", Object.keys(comments[0]), comments));
  add("community_db", insertSql("post_likes", ["post_id", "user_id", "created_at", "vote"], postLikes));
  add("community_db", insertSql("community_reports", Object.keys(communityReports[0]), communityReports));
  add("community_db", insertSql("community_moderation_actions", Object.keys(communityMod[0]), communityMod));
  add("admin_db", insertSql("moderation_cases", Object.keys(moderationCases[0]), moderationCases));
  add("admin_db", insertSql("moderation_actions", Object.keys(moderationActions[0]), moderationActions));
  add("admin_db", insertSql("audit_logs", Object.keys(adminAudit[0]), adminAudit));

  // ----- etkinlikler -----
  const events = [];
  const platforms = [];
  const participations = [];
  const polls = [];
  const pollOptions = [];
  const pollVotes = [];
  const reminders = [];
  const organizers = [admin, ...moderators, ...creators];
  const eventPlan = [
    ...Array.from({ length: 6 }, () => ({ when: "past" })),
    ...Array.from({ length: 8 }, () => ({ when: "future" })),
    { when: "cancelled" },
  ];
  eventPlan.forEach((plan, i) => {
    const tpl = i === 3 || i === 10 ? EVENT_TEMPLATES[3] : rng.pick(EVENT_TEMPLATES.filter((t) => t.type !== "POLL"));
    const game = tpl.type === "TOURNAMENT" || tpl.type === "GAME_NIGHT" ? rng.weighted(mains, gameWeight) : null;
    const organizer = rng.pick(organizers);
    const startBase = plan.when === "past" ? between(ANCHOR - 120 * DAY, ANCHOR - 3 * DAY) : between(ANCHOR + 2 * DAY, ANCHOR + 45 * DAY);
    const start = new Date(startBase);
    start.setUTCHours(tpl.type === "POLL" ? 9 : 17, 0, 0, 0);
    const startsAt = start.getTime();
    const endsAt = startsAt + tpl.hours * HOUR;
    const created = Math.min(startsAt - rng.int(7, 21) * DAY, ANCHOR - DAY);
    const status = plan.when === "past" ? "COMPLETED" : plan.when === "cancelled" ? "CANCELLED" : "PLANNED";
    const id = rng.uuid();
    const capacity = tpl.capacity;
    const pool = active.filter((u) => u.createdAt < created);
    const joiners = rng.sample(pool, Math.min(capacity ?? 60, rng.int(5, capacity ? capacity : 45)));
    let current = 0;
    for (const u of joiners) {
      const joined = between(created, Math.min(startsAt, ANCHOR) - HOUR);
      let pStatus = status === "COMPLETED" ? (rng.chance(0.85) ? "ATTENDED" : "CANCELLED_BY_USER") : status === "CANCELLED" ? "CANCELLED_BY_EVENT" : rng.chance(0.9) ? "ACTIVE" : "CANCELLED_BY_USER";
      const cancelledAt = pStatus.startsWith("CANCELLED") ? (pStatus === "CANCELLED_BY_EVENT" ? created + 3 * DAY : between(joined, Math.min(startsAt, ANCHOR) - MIN)) : null;
      if (pStatus === "ACTIVE" || pStatus === "ATTENDED") current++;
      participations.push({ id: rng.uuid(), event_id: id, user_id: u.id, status: pStatus, joined_at: ts(joined), cancelled_at: cancelledAt ? ts(cancelledAt) : null, created_at: ts(joined), updated_at: ts(cancelledAt ?? (pStatus === "ATTENDED" ? endsAt : joined)), version: pStatus === "ACTIVE" ? 0 : 1 });
      if (pStatus === "ACTIVE" && rng.chance(0.5)) reminders.push({ event_id: id, user_id: u.id, starts_at: ts(startsAt), created_at: ts(joined) });
      if (pStatus === "CANCELLED_BY_EVENT") {
        notify({ user_id: u.id, type: "EVENT_CANCELLED", title_key: "notification.eventCancelled", params: json({ eventTitle: tpl.title.replaceAll("{game}", game?.title ?? ""), startsAt: ts(startsAt).toISOString(), endsAt: ts(endsAt).toISOString(), count: 1 }), target_type: "EVENT", target_id: id, actor_id: organizer.id, created_at: ts(cancelledAt) });
      }
    }
    const title = tpl.title.replaceAll("{game}", game?.title ?? "").slice(0, 120);
    events.push({ id, organizer_id: organizer.id, type: tpl.type, title, description: tpl.description, starts_at: ts(startsAt), ends_at: ts(endsAt), status, created_at: ts(created), updated_at: ts(status === "CANCELLED" ? created + 3 * DAY : created), version: status === "PLANNED" ? 0 : 1, game_id: game?.id ?? null, capacity, participant_count: current, _title: title });
    for (const p of rng.sample(["PC", "PLAYSTATION", "XBOX", "NINTENDO_SWITCH"], tpl.type === "TOURNAMENT" ? 1 : rng.int(1, 3))) platforms.push({ event_id: id, platform: p });
    if (tpl.type === "POLL") {
      const pollId = rng.uuid();
      polls.push({ id: pollId, event_id: id, question: "Bir sonraki oyun gecesinde hangi oyunu oynayalım?", created_at: ts(created), updated_at: ts(created), version: 0 });
      const options = rng.sample(mains.filter((g) => famous.test(g.title)), 4).map((g, position) => ({ id: rng.uuid(), poll_id: pollId, position, label: g.title.slice(0, 100) }));
      pollOptions.push(...options);
      for (const u of rng.sample(pool, rng.int(10, 40))) {
        const at = between(created, Math.min(endsAt, ANCHOR) - MIN);
        pollVotes.push({ poll_id: pollId, user_id: u.id, option_id: rng.pick(options).id, created_at: ts(at), updated_at: ts(at) });
      }
    }
  });
  add("event_db", insertSql("events", ["id", "organizer_id", "type", "title", "description", "starts_at", "ends_at", "status", "created_at", "updated_at", "version", "game_id", "capacity", "participant_count"], events));
  add("event_db", insertSql("event_platforms", ["event_id", "platform"], platforms));
  add("event_db", insertSql("event_participations", Object.keys(participations[0]), participations));
  add("event_db", insertSql("event_polls", Object.keys(polls[0]), polls));
  add("event_db", insertSql("event_poll_options", Object.keys(pollOptions[0]), pollOptions));
  add("event_db", insertSql("event_poll_votes", Object.keys(pollVotes[0]), pollVotes));
  add("event_db", insertSql("event_reminders", ["event_id", "user_id", "starts_at", "created_at"], reminders));

  // ----- içerik (haber, duyuru, kullanıcı içeriği) -----
  const catByCode = Object.fromEntries(ref.categories.map((c) => [`${c.kind}:${c.code}`, c.id]));
  const contents = [];
  const translations = [];
  const assignments = [];
  const sources = [];
  const votes = [];
  const contentComments = [];
  const genreToCategory = (g) => {
    const genres = g?.genres || [];
    const map = [["shooter", "SHOOTER"], ["role-playing", "RPG"], ["rpg", "RPG"], ["strategy", "STRATEGY"], ["racing", "RACING"], ["survival", "SURVIVAL"], ["horror", "HORROR"], ["puzzle", "PUZZLE"], ["platform", "PLATFORMER"], ["indie", "INDIE"], ["adventure", "ADVENTURE"], ["action", "ACTION"], ["simulation", "SIMULATION"], ["sports", "SPORTS"]];
    const out = new Set();
    for (const [needle, code] of map) if (genres.some((x) => x.includes(needle)) && catByCode[`GENRE:${code}`]) out.add(catByCode[`GENRE:${code}`]);
    return [...out].slice(0, 2);
  };
  const steamAppUrl = (g) => {
    const m = /\/apps\/(\d+)\//.exec(g?.cover_url || "");
    return m ? `https://store.steampowered.com/app/${m[1]}/` : null;
  };
  const addContent = ({ author, type, item, game, eventId = null, featured = false, en = false }) => {
    const id = rng.uuid();
    const title = item.title.replaceAll("{game}", game?.title ?? "").slice(0, 150);
    const body = item.body.replaceAll("{game}", game?.title ?? "");
    const published = between(Math.max(since(author, 20), ANCHOR - 200 * DAY), ANCHOR - 2 * HOUR);
    const status = type === "USER_CONTENT" && rng.chance(0.15) ? "DRAFT" : "PUBLISHED";
    const created = published - rng.int(1, 48) * HOUR;
    const row = {
      id, author_id: author.id, type, status, default_locale: "tr", content_hash: sha256(`${type}\n${title}\n${body}`), created_at: ts(created), updated_at: ts(status === "DRAFT" ? created : published), deleted_at: null,
      version: status === "DRAFT" ? 0 : 1, game_id: game?.id ?? null, published_at: status === "DRAFT" ? null : ts(published), featured: featured && status === "PUBLISHED",
      featured_at: featured && status === "PUBLISHED" ? ts(published + HOUR) : null, featured_by: featured && status === "PUBLISHED" ? admin.id : null, removed_at: null, removed_by: null, removed_reason: null,
      event_id: eventId, campaign_starts_at: null, campaign_ends_at: null, upvote_count: 0, downvote_count: 0, comment_count: 0, source_publication_date: type === "NEWS" ? ts(published).toISOString().slice(0, 10) : null,
    };
    contents.push(row);
    translations.push({ content_id: id, locale: "tr", title, summary: item.summary, body });
    if (en) translations.push({ content_id: id, locale: "en", title: `${game ? game.title + ": " : ""}${item.enTitle ?? "Update"}`.slice(0, 150), summary: item.enSummary ?? "Summary in English is available for this article.", body: item.enBody ?? "The English version of this article summarises the main points of the Turkish original." });
    const cats = new Set([...(item.topics || []).map((t) => catByCode[`TOPIC:${t}`]).filter(Boolean), ...genreToCategory(game)]);
    if (game) cats.add(catByCode["PLATFORM:PC"]);
    for (const c of cats) if (c) assignments.push({ content_id: id, category_id: c });
    if (type === "NEWS") {
      const url = steamAppUrl(game);
      if (url) sources.push({ id: rng.uuid(), content_id: id, title: `${game.title} mağaza sayfası`, url, source_date: row.source_publication_date, sort_order: 0 });
    }
    if (status === "PUBLISHED") {
      let up = 0;
      let down = 0;
      for (const voter of rng.sample(active, rng.int(2, 30))) {
        if (voter.id === author.id) continue;
        const direction = rng.chance(0.9) ? "UP" : "DOWN";
        direction === "UP" ? up++ : down++;
        const at = between(published, ANCHOR - MIN);
        votes.push({ content_id: id, user_id: voter.id, direction, created_at: ts(at), updated_at: ts(at) });
      }
      row.upvote_count = up;
      row.downvote_count = down;
      const top = [];
      for (const c of rng.sample(active, rng.int(0, 6))) {
        const at = between(published, ANCHOR - MIN);
        const comment = { id: rng.uuid(), content_id: id, parent_id: null, author_id: c.id, body: rng.pick(COMMENTS), status: "VISIBLE", created_at: ts(at), updated_at: ts(at), version: 0 };
        contentComments.push(comment);
        top.push(comment);
      }
      for (const parent of top.filter(() => rng.chance(0.25))) {
        const at = between(parent.created_at.getTime(), ANCHOR - MIN);
        contentComments.push({ id: rng.uuid(), content_id: id, parent_id: parent.id, author_id: rng.pick(active).id, body: rng.pick(REPLIES), status: "VISIBLE", created_at: ts(at), updated_at: ts(at), version: 0 });
      }
      row.comment_count = contentComments.filter((c) => c.content_id === id && c.status === "VISIBLE").length;
    }
    return row;
  };
  const newsGames = rng.sample(mains.filter((g) => famous.test(g.title)), 10).concat(rng.sample(mains.filter((g) => !famous.test(g.title)), 8));
  newsGames.forEach((g, i) => addContent({ author: rng.pick([admin, ...creators]), type: "NEWS", item: rng.pick(NEWS_ITEMS), game: g, featured: i < 2, en: i % 4 === 0 }));
  HARDWARE_NEWS.forEach((item) => addContent({ author: rng.pick(creators), type: "NEWS", item, game: null }));
  const newYearEvent = events.find((e) => e.status === "PLANNED" && e.type === "TOURNAMENT") || events.find((e) => e.status === "PLANNED");
  ANNOUNCEMENTS.forEach((item, i) => addContent({ author: admin, type: "ANNOUNCEMENT", item, game: null, eventId: i === 0 ? newYearEvent?.id ?? null : null }));
  for (let i = 0; i < 12; i++) {
    const author = rng.pick(active.filter((u) => u.kind === "player"));
    const item = rng.pick(USER_CONTENT);
    const lib = libraries.get(author.id);
    const game = item.title.includes("{game}") ? (lib.length ? rng.pick(lib).game : rng.pick(mains)) : null;
    if (contents.some((c) => c.author_id === author.id && c.content_hash === sha256(`USER_CONTENT\n${item.title.replaceAll("{game}", game?.title ?? "").slice(0, 150)}\n${item.body.replaceAll("{game}", game?.title ?? "")}`))) continue;
    addContent({ author, type: "USER_CONTENT", item, game });
  }
  const contentCols = Object.keys(contents[0]);
  add("content_db", insertSql("contents", contentCols, contents));
  add("content_db", insertSql("content_translations", ["content_id", "locale", "title", "summary", "body"], translations));
  add("content_db", insertSql("content_category_assignments", ["content_id", "category_id"], assignments));
  add("content_db", insertSql("content_sources", ["id", "content_id", "title", "url", "source_date", "sort_order"], sources));
  add("content_db", insertSql("content_votes", ["content_id", "user_id", "direction", "created_at", "updated_at"], votes));
  add("content_db", insertSql("content_comments", Object.keys(contentComments[0]), contentComments));

  // ----- donanım -----
  const hwProfiles = [];
  const hwComponents = [];
  const hwCategoryVis = [];
  const usedProducts = [];
  const byCat = (cat) => ref.products.filter((p) => p.category === cat);
  const cpus = byCat("CPU");
  const boardsFor = (cpu) => {
    const amd5 = /Ryzen \d 5\d{3}/.test(cpu.model);
    const amd7 = /Ryzen \d [79]\d{3}/.test(cpu.model);
    const socket = amd5 ? "AM4" : amd7 ? "AM5" : "LGA1700";
    const list = byCat("MOTHERBOARD").filter((b) => b.socket === socket);
    return { list: list.length ? list : byCat("MOTHERBOARD"), ddr: socket === "AM5" ? "DDR5" : socket === "AM4" ? "DDR4" : rng.pick(["DDR4", "DDR5"]) };
  };
  const component = (profileId, at, p, extra = {}) => ({
    id: rng.uuid(), profile_id: profileId, product_id: p?.id ?? null, brand_id: p?.brand_id ?? null, category: p?.category ?? extra.category, model_name: p?.model ?? extra.model, brand_name: p?.brand ?? extra.brand ?? null,
    quantity: extra.quantity ?? 1, source: "MANUAL", sync_component_key: null, capacity_gb: p?.capacity_gb ?? null, clock_mhz: p?.clock_mhz ?? null, core_count: p?.core_count ?? null, power_watts: p?.power_watts ?? extra.power ?? null,
    memory_type: p?.memory_type ?? null, socket: p?.socket ?? null, interface_type: p?.interface_type ?? null, form_factor: p?.form_factor ?? null, version: 0, created_at: ts(at), updated_at: ts(at),
  });
  for (const u of visibleUsers.filter(() => rng.chance(0.68))) {
    const count = rng.chance(0.2) ? 2 : 1;
    for (let k = 0; k < count; k++) {
      const id = rng.uuid();
      const at = between(since(u, 1), ANCHOR - HOUR);
      const laptop = k === 1 || rng.chance(0.15);
      hwProfiles.push({ id, user_id: u.id, name: laptop ? "Laptop" : rng.pick(PROFILE_NAMES.filter((n) => n !== "Laptop")), device_type: laptop ? "LAPTOP" : "DESKTOP", source: "MANUAL", visibility: rng.weighted([["PUBLIC", 6], ["FRIENDS", 3], ["PRIVATE", 1]], (x) => x[1])[0], version: 0, created_at: ts(at), updated_at: ts(at), case_color: laptop ? "BLACK" : rng.pick(["BLACK", "BLACK", "WHITE", "GRAPHITE", "RED"]) });
      const cpu = rng.pick(cpus);
      const gpu = rng.pick(byCat("GPU"));
      const parts = [cpu, gpu];
      if (!laptop) {
        const { list, ddr } = boardsFor(cpu);
        parts.push(rng.pick(list));
        const rams = byCat("RAM").filter((r) => r.memory_type === ddr);
        hwComponents.push(component(id, at, rng.pick(rams.length ? rams : byCat("RAM")), { quantity: rng.pick([1, 2, 2]) }));
      }
      parts.push(rng.pick(byCat("STORAGE")));
      for (const p of parts) hwComponents.push(component(id, at, p));
      usedProducts.push(...parts);
      if (!laptop) {
        const [brand, model, power] = rng.pick(PERIPHERALS.PSU);
        hwComponents.push(component(id, at, null, { category: "PSU", brand, model, power }));
        const [cb, cm] = rng.pick(PERIPHERALS.COOLING);
        hwComponents.push(component(id, at, null, { category: "COOLING", brand: cb, model: cm }));
      }
      for (const cat of ["MONITOR", "KEYBOARD", "MOUSE", "HEADSET"]) {
        if (!rng.chance(0.7)) continue;
        const [brand, model] = rng.pick(PERIPHERALS[cat]);
        hwComponents.push(component(id, at, null, { category: cat, brand, model }));
      }
      if (rng.chance(0.25)) hwCategoryVis.push({ profile_id: id, category: rng.pick(["MONITOR", "HEADSET", "STORAGE"]), visibility: "PRIVATE" });
    }
  }
  const hwReviews = [];
  const reviewedPairs = new Set();
  for (const prof of hwProfiles) {
    if (!rng.chance(0.45)) continue;
    const comps = hwComponents.filter((c) => c.profile_id === prof.id && c.product_id);
    for (const c of rng.sample(comps, rng.int(1, 2))) {
      const key = `${c.product_id}|${prof.user_id}`;
      if (reviewedPairs.has(key) || !HW_REVIEWS[c.category]) continue;
      reviewedPairs.add(key);
      const body = `${rng.pick(HW_REVIEWS[c.category])} ${c.brand_name ?? ""} ${c.model_name} ile ${rng.int(2, 18)} aydır kullanıyorum.`.replace(/\s+/g, " ").trim();
      const at = between(prof.created_at.getTime(), ANCHOR - MIN);
      hwReviews.push({ id: rng.uuid(), product_id: c.product_id, user_id: prof.user_id, body, rating: Math.max(1, Math.min(5, Math.round((3 + rng.next() * 2.2) * 2) / 2)), body_hash: sha256(body), status: "VISIBLE", version: 0, created_at: ts(at), updated_at: ts(at), deleted_at: null });
    }
  }
  const deals = [];
  const dealComments = [];
  const dealVotes = [];
  for (let i = 0; i < 26; i++) {
    const tpl = rng.weighted(DEAL_TEMPLATES, (t) => (t.category === "HARDWARE" ? 4 : t.category === "GAMES" ? 4 : 1));
    const author = rng.pick(active);
    const game = rng.weighted(mains, gameWeight);
    const pct = rng.pick([20, 25, 33, 40, 50, 60, 75]);
    const item = rng.pick(tpl.items).replaceAll("{game}", game.title);
    const title = tpl.title.replaceAll("{item}", item).replaceAll("{pct}", String(pct)).slice(0, 160);
    const oldPrice = Math.round(rng.int(tpl.price[0], tpl.price[1]) / 10) * 10 - 0.01;
    const newPrice = Math.round(oldPrice * (100 - pct)) / 100;
    const sourceName = rng.pick(tpl.source);
    const created = between(since(author, 2), ANCHOR - HOUR);
    const endsAt = created + rng.int(3, 21) * DAY;
    const id = rng.uuid();
    const sourceUrl = tpl.category === "GAMES" && sourceName === "Steam" ? steamAppUrl(game) ?? DEAL_SOURCE_URL.Steam : DEAL_SOURCE_URL[sourceName];
    const row = { id, author_id: author.id, category: tpl.category, title, body: `${item} ${sourceName} üzerinde ${oldPrice.toFixed(2)} TL yerine ${newPrice.toFixed(2)} TL. Kampanya stoklarla sınırlı, kaçırmayın.`, source_name: sourceName, source_url: sourceUrl, old_price: oldPrice, new_price: newPrice, currency: "TRY", ends_at: ts(endsAt), status: "VISIBLE", upvote_count: 0, comment_count: 0, version: 0, created_at: ts(created), updated_at: ts(created), deleted_at: null, downvote_count: 0 };
    let up = 0;
    let down = 0;
    for (const voter of rng.sample(active, rng.int(0, 25))) {
      if (voter.id === author.id) continue;
      const direction = rng.chance(0.82) ? "UP" : "DOWN";
      direction === "UP" ? up++ : down++;
      dealVotes.push({ id: rng.uuid(), post_id: id, user_id: voter.id, created_at: ts(between(created, ANCHOR - MIN)), direction });
    }
    const n = rng.int(0, 5);
    for (let k = 0; k < n; k++) {
      const at = between(created, ANCHOR - MIN);
      dealComments.push({ id: rng.uuid(), post_id: id, parent_id: null, author_id: rng.pick(active).id, body: rng.pick(DEAL_COMMENTS), status: "VISIBLE", version: 0, created_at: ts(at), updated_at: ts(at), deleted_at: null });
    }
    row.upvote_count = up;
    row.downvote_count = down;
    row.comment_count = n;
    deals.push(row);
  }
  add("hardware_db", insertSql("hardware_profiles", Object.keys(hwProfiles[0]), hwProfiles));
  add("hardware_db", insertSql("hardware_profile_components", Object.keys(hwComponents[0]), hwComponents));
  add("hardware_db", insertSql("hardware_profile_category_visibility", ["profile_id", "category", "visibility"], hwCategoryVis));
  add("hardware_db", insertSql("hardware_reviews", Object.keys(hwReviews[0]), hwReviews));
  add("hardware_db", insertSql("hardware_deal_posts", Object.keys(deals[0]), deals));
  add("hardware_db", insertSql("hardware_deal_comments", Object.keys(dealComments[0]), dealComments));
  add("hardware_db", insertSql("hardware_deal_votes", Object.keys(dealVotes[0]), dealVotes));

  // ----- bildirimler -----
  const notificationCols = ["id", "user_id", "type", "title_key", "params", "target_type", "target_id", "source_event_id", "actor_id", "read_at", "created_at", "updated_at"];
  add("notification_db", insertSql("notifications", notificationCols, notifications.map((n) => ({ ...n, updated_at: n.read_at || n.created_at }))));

  // ----- mail kayıtları (içerik ve alıcı adresi saklanmaz) -----
  const mails = [];
  const attempts = [];
  // mail-service 90 günden eski gönderim kayıtlarını siler; yalnız son 85 günün kayıtları üretilir.
  for (const u of users) {
    const items = [["EMAIL_VERIFICATION", u.createdAt + 5_000]];
    if (u.verifiedAt) items.push(["WELCOME", u.verifiedAt + 10_000]);
    for (const [type, at] of items.filter(([, t]) => t >= ANCHOR - 85 * DAY)) {
      const id = rng.uuid();
      const sentAt = at + rng.int(200, 4000);
      mails.push({ id, idempotency_key: rng.uuid(), request_hash: rng.hex(64), type, recipient_user_id: u.id, recipient_email: null, recipient_masked: maskEmail(u.email), locale: "tr", payload_encrypted: null, payload_key_version: 1, status: "SENT", attempts: 1, next_attempt_at: ts(at), lease_until: null, expires_at: ts(at + DAY), last_error_code: null, created_at: ts(at), updated_at: ts(sentAt), sent_at: ts(sentAt), version: 2, caller: "auth-service" });
      attempts.push({ id: rng.uuid(), message_id: id, attempt_no: 1, attempted_at: ts(sentAt), result: "SENT", smtp_code: 250, error_code: null, duration_ms: rng.int(120, 1800) });
    }
  }
  add("mail_db", insertSql("mail_messages", Object.keys(mails[0]), mails));
  add("mail_db", insertSql("mail_delivery_attempts", Object.keys(attempts[0]), attempts));

  const stats = {
    accounts: users.length, friendships: friendships.size, libraryEntries: libraryRows.length, reviews: reviews.length, ratings: ratings.length,
    conversations: conversations.length, messages: messages.length, lfpListings: lfpListings.length, forums: forums.length, posts: posts.length + repostRows.length,
    comments: comments.length, contents: contents.length, events: events.length, hardwareProfiles: hwProfiles.length, hardwareReviews: hwReviews.length, deals: deals.length,
    notifications: notifications.length, mails: mails.length,
  };
  return { sql, stats, mockUsernames: users.map((u) => u.username) };
}

// ---------- Docker / psql ----------

export function assertTestdataContainer(name) {
  if (!/^ltz-testdata-[a-z0-9-]+$/.test(name)) throw new Error(`Yalnız ltz-testdata-* konteynerine yazılır: ${name}`);
}

function psql(container, db, input, extra = []) {
  const result = spawnSync("docker", ["exec", "-i", container, "sh", "-c", `psql -X -q -U "$POSTGRES_USER" -d ${db} -v ON_ERROR_STOP=1 ${extra.join(" ")}`], { input, encoding: "utf8", maxBuffer: 256 * 1024 * 1024 });
  if (result.status !== 0) throw new Error(`${db}: ${(result.stderr || result.stdout || "").trim().slice(0, 2000)}`);
  return result.stdout;
}

const queryJson = (container, db, query) => JSON.parse(psql(container, db, `select coalesce(json_agg(t), '[]'::json) from (${query}) t;`, ["-At"]).trim() || "[]");

export function loadReference(container) {
  const games = queryJson(container, "game_db", `
    select g.id, g.title, g.game_type, g.origin, g.metadata_completeness,
           (select m.url from game_media m where m.game_id = g.id and m.type = 'COVER' order by m.sort_order limit 1) as cover_url,
           coalesce((select array_agg(t.code order by t.code) from game_terms gt join catalog_terms t on t.id = gt.term_id
                     where gt.game_id = g.id and t.kind = 'GENRE'), '{}') as genres
      from games g where g.status = 'ACTIVE' order by g.title`);
  const products = queryJson(container, "hardware_db", `
    select * from (
      select p.id, p.category, p.model, p.capacity_gb, p.clock_mhz, p.core_count, p.power_watts, p.memory_type, p.socket, p.interface_type, p.form_factor,
             b.id as brand_id, b.name as brand,
             row_number() over (partition by p.category order by md5(p.id::text)) as rn
        from hardware_products p
        join hardware_product_brands pb on pb.product_id = p.id
        join hardware_brands b on b.id = pb.brand_id
       where p.status = 'ACTIVE' and p.catalog_published
         and (
           (p.category = 'CPU' and p.model ~ '^(Ryzen [579] [579][0-9]00X?(3D)?|Core i[579]-1[234][0-9]00K?F?)$')
        or (p.category = 'GPU' and p.model ~* '(RTX ?(30[67]0|40[6-8]0)|RX ?(66|67|76|77|78)00)')
        or (p.category = 'MOTHERBOARD' and p.socket in ('AM4','AM5','LGA1700') and p.model ~* '(B550|B650|B760|X670|Z790)' and b.name in ('Asus','MSI','Gigabyte','ASRock'))
        or (p.category = 'RAM' and p.capacity_gb in (16, 32) and b.name in ('Corsair','Kingston','G.Skill','Crucial') and p.memory_type in ('DDR4','DDR5'))
        or (p.category = 'STORAGE' and p.capacity_gb between 500 and 2000 and b.name in ('Samsung','Western Digital','Kingston','Crucial'))
         )
    ) x where rn <= 40 order by category, rn`);
  const categories = queryJson(container, "content_db", "select id, code, kind from content_categories");
  const roles = queryJson(container, "auth_db", "select id, code from roles");
  for (const cat of ["CPU", "GPU", "MOTHERBOARD", "RAM", "STORAGE"]) {
    if (!products.some((p) => p.category === cat)) throw new Error(`Donanım kataloğunda ${cat} örneği bulunamadı`);
  }
  if (games.length < 20) throw new Error("Oyun kataloğu yüklü değil (game_db boş)");
  return { games, products, categories, roles };
}

/** Migration veya katalog içe aktarımıyla gelen, sıfırlamada korunan tablolar. */
export const KEEP_TABLES = new Set([
  "flyway_schema_history", "roles", "content_categories",
  "hardware_brands", "hardware_dataset_import_runs", "hardware_product_brands", "hardware_product_sources", "hardware_products",
]);

export const TARGET_DBS = ["auth_db", "user_db", "social_db", "library_db", "review_db", "messaging_db", "lfp_db", "community_db", "event_db", "content_db", "hardware_db", "notification_db", "mail_db", "admin_db"];

async function main(argv) {
  const containerIdx = argv.indexOf("--container");
  const container = containerIdx >= 0 ? argv[containerIdx + 1] : "ltz-testdata-postgres-1";
  assertTestdataContainer(container);
  const ref = loadReference(container);
  const { sql, stats } = buildDataset(ref);
  if (argv.includes("--dry-run")) {
    console.log(JSON.stringify(stats, null, 2));
    return;
  }
  if (argv.includes("--reset")) {
    for (const db of TARGET_DBS) {
      const tables = psql(container, db, "select tablename from pg_tables where schemaname='public' order by 1;", ["-At"]).split(/\r?\n/).filter((t) => t && !KEEP_TABLES.has(t));
      if (tables.length) psql(container, db, `set session_replication_role = replica; truncate ${tables.map((t) => `"${t}"`).join(", ")};`, ["-1"]);
    }
    console.log("  sıfırlandı");
  }
  for (const db of TARGET_DBS) {
    if (!sql[db]) continue;
    const exists = psql(container, db, "select exists(select 1 from pg_tables where schemaname='public' and tablename='flyway_schema_history');", ["-At"]).trim();
    if (exists !== "t") throw new Error(`${db}: migration uygulanmamış`);
    const firstTable = /insert into (\w+)/.exec(sql[db][0])[1];
    if (psql(container, db, `select exists(select 1 from ${firstTable});`, ["-At"]).trim() === "t") {
      console.log(`  = ${db} zaten dolu, atlandı`);
      continue;
    }
    psql(container, db, `set client_min_messages = warning;\n${sql[db].join("\n")}\n`, ["-1"]);
    console.log(`  ✓ ${db}`);
  }
  console.log(JSON.stringify(stats, null, 2));
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) {
  main(process.argv.slice(2)).catch((error) => {
    console.error(`HATA: ${error.message}`);
    process.exit(1);
  });
}
