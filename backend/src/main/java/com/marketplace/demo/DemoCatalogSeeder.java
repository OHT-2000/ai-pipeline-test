package com.marketplace.demo;

import com.marketplace.identity.application.PasswordHasher;
import com.marketplace.selling.application.ObjectStorage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fills an empty catalogue with 100 published listings so the storefront can be judged with real
 * content. Off unless {@code app.demo.seed=true}; it never touches a catalogue that already has
 * live listings.
 */
@Component
@ConditionalOnProperty(name = "app.demo.seed", havingValue = "true")
public class DemoCatalogSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoCatalogSeeder.class);
    private static final int TARGET = 100;
    private static final int WIDTH = 800;
    private static final int HEIGHT = 600;

    private static final List<String> SELLERS = List.of(
            "Marta Okafor", "Tomasz Nowak", "Ines Duarte", "Lars Berg", "Ayla Demir", "Rui Almeida");
    private static final List<String> CITIES = List.of(
            "Lisbon", "Berlin", "Porto", "Krakow", "Utrecht", "Ghent");

    /** display name, email, role, city — seeded so the staff screens can be reached. */
    private static final String[][] STAFF = {
            {"Demo Admin", "demo.admin@example.test", "ADMIN", "Lisbon"},
            {"Demo Moderator", "demo.moderator@example.test", "MODERATOR", "Berlin"},
    };

    /** title, category, condition, sale mode, price in EUR. */
    private static final String[][] ITEMS = {
            {"Nikon FM2 with 50mm lens", "Cameras", "NEW", "FIXED_PRICE", "420.00"},
            {"Leica M6 body, recently serviced", "Cameras", "LIKE_NEW", "AUCTION", "2600.00"},
            {"Olympus OM-1 and three lenses", "Cameras", "GOOD", "FIXED_PRICE", "310.00"},
            {"Polaroid SX-70 restored", "Cameras", "GOOD", "AUCTION", "180.00"},
            {"Canon AE-1 Program, tested", "Cameras", "GOOD", "FIXED_PRICE", "165.00"},
            {"Mid-century teak sideboard", "Furniture", "GOOD", "AUCTION", "650.00"},
            {"Danish lounge chair, sheepskin", "Furniture", "LIKE_NEW", "FIXED_PRICE", "890.00"},
            {"Oak dining table, seats six", "Furniture", "GOOD", "FIXED_PRICE", "540.00"},
            {"Brass floor lamp, 1970s", "Furniture", "GOOD", "FIXED_PRICE", "210.00"},
            {"Walnut bookshelf, tall", "Furniture", "FAIR", "AUCTION", "180.00"},
            {"Omega Seamaster automatic", "Watches", "LIKE_NEW", "AUCTION", "1750.00"},
            {"Seiko 5 on leather strap", "Watches", "GOOD", "FIXED_PRICE", "140.00"},
            {"Tissot PRX quartz, boxed", "Watches", "LIKE_NEW", "FIXED_PRICE", "320.00"},
            {"Vintage Vostok Amphibia", "Watches", "FAIR", "AUCTION", "95.00"},
            {"Braun wall clock, Dieter Rams", "Watches", "GOOD", "FIXED_PRICE", "260.00"},
            {"Vinyl: Kind of Blue, first press", "Music", "GOOD", "AUCTION", "120.00"},
            {"Technics SL-1200 turntable", "Music", "GOOD", "FIXED_PRICE", "980.00"},
            {"Marantz 2230 receiver", "Music", "FAIR", "AUCTION", "540.00"},
            {"KEF LS50 speakers, pair", "Music", "LIKE_NEW", "FIXED_PRICE", "760.00"},
            {"Jazz collection, 40 LPs", "Music", "GOOD", "FIXED_PRICE", "150.00"},
            {"First edition, The Hobbit", "Books", "FAIR", "AUCTION", "1400.00"},
            {"Penguin classics, 25 volumes", "Books", "GOOD", "FIXED_PRICE", "85.00"},
            {"Architecture monographs, set of 6", "Books", "LIKE_NEW", "FIXED_PRICE", "120.00"},
            {"Atlas from 1923, foxed", "Books", "FAIR", "FIXED_PRICE", "70.00"},
            {"Signed poetry collection", "Books", "GOOD", "AUCTION", "60.00"},
            {"Wool overcoat, size 52", "Clothing", "LIKE_NEW", "FIXED_PRICE", "175.00"},
            {"Leather bomber jacket, 1980s", "Clothing", "GOOD", "AUCTION", "230.00"},
            {"Selvedge denim, unworn", "Clothing", "NEW", "FIXED_PRICE", "95.00"},
            {"Silk scarf, hand rolled", "Clothing", "LIKE_NEW", "FIXED_PRICE", "65.00"},
            {"Dr Martens 1460, size 43", "Clothing", "GOOD", "FIXED_PRICE", "80.00"},
            {"Handmade ceramic bowl set", "Home", "NEW", "FIXED_PRICE", "78.00"},
            {"Copper saucepan, tin lined", "Home", "GOOD", "AUCTION", "140.00"},
            {"Linen duvet cover, king", "Home", "LIKE_NEW", "FIXED_PRICE", "110.00"},
            {"Cast iron casserole, 5L", "Home", "GOOD", "FIXED_PRICE", "85.00"},
            {"Enamel coffee pot, French", "Home", "GOOD", "AUCTION", "55.00"},
            {"Raleigh Record Ace, restored", "Bicycles", "GOOD", "AUCTION", "620.00"},
            {"Brooks B17 saddle, broken in", "Bicycles", "GOOD", "FIXED_PRICE", "70.00"},
            {"Vintage steel road frame", "Bicycles", "FAIR", "FIXED_PRICE", "240.00"},
            {"Pannier set, waterproof", "Bicycles", "LIKE_NEW", "FIXED_PRICE", "95.00"},
            {"Bicycle repair stand", "Bicycles", "GOOD", "FIXED_PRICE", "120.00"},
            {"Mechanical keyboard, brass case", "Electronics", "LIKE_NEW", "FIXED_PRICE", "210.00"},
            {"Sony Walkman WM-EX, working", "Electronics", "GOOD", "AUCTION", "130.00"},
            {"Macintosh SE, boots", "Electronics", "FAIR", "AUCTION", "400.00"},
            {"Game Boy Color, boxed", "Electronics", "GOOD", "FIXED_PRICE", "150.00"},
            {"Studio headphones, open box", "Electronics", "LIKE_NEW", "FIXED_PRICE", "180.00"},
            {"Woodworking chisel set", "Tools", "GOOD", "FIXED_PRICE", "90.00"},
            {"Stanley No. 4 plane, tuned", "Tools", "GOOD", "AUCTION", "110.00"},
            {"Japanese pull saw", "Tools", "NEW", "FIXED_PRICE", "60.00"},
            {"Workbench vice, 6 inch", "Tools", "FAIR", "FIXED_PRICE", "75.00"},
            {"Bit and brace drill", "Tools", "GOOD", "FIXED_PRICE", "45.00"},
            {"Watercolour landscape, framed", "Art", "GOOD", "AUCTION", "340.00"},
            {"Screen print, numbered 12/50", "Art", "LIKE_NEW", "FIXED_PRICE", "180.00"},
            {"Bronze study, small", "Art", "GOOD", "AUCTION", "520.00"},
            {"Mid-century poster, original", "Art", "FAIR", "FIXED_PRICE", "140.00"},
            {"Sketchbook, 1960s", "Art", "GOOD", "FIXED_PRICE", "60.00"},
    };

    private static final String[] DESCRIPTIONS = {
            "Kept indoors in a smoke-free home and photographed from every angle. Any wear is visible "
                    + "in the photos, and I am happy to answer questions before you commit.",
            "This has been in the family for years and works exactly as it should. I have tested every "
                    + "function and included a photo of the smallest flaw so there are no surprises.",
            "Bought new, used gently and stored covered. It comes with everything shown in the pictures, "
                    + "and I can pack it for shipping at cost.",
            "Honest description: the finish shows light marks from normal use, the mechanism is sound, "
                    + "and nothing is missing. Extra photos on request.",
    };

    private static final String DEMO_PASSWORD = "Demo1234!";

    private final JdbcTemplate jdbc;
    private final ObjectStorage storage;
    private final PasswordHasher passwordHasher;

    public DemoCatalogSeeder(JdbcTemplate jdbc, ObjectStorage storage, PasswordHasher passwordHasher) {
        this.jdbc = jdbc;
        this.storage = storage;
        this.passwordHasher = passwordHasher;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ensureStaff();
        Long live = jdbc.queryForObject("select count(*) from listing where status = 'ACTIVE'", Long.class);
        if (live != null && live > 0) {
            log.info("Demo catalogue seed skipped: {} live listings already exist", live);
            repairMissingObjects();
            return;
        }
        List<UUID> categories = jdbc.queryForList("select id from category order by slug", UUID.class);
        if (categories.isEmpty()) {
            log.warn("Demo catalogue seed skipped: no categories found");
            return;
        }
        List<UUID> sellers = ensureSellers();
        Instant now = Instant.now();
        int created = 0;
        for (int index = 0; index < TARGET; index += 1) {
            String[] item = ITEMS[index % ITEMS.length];
            UUID categoryId = categoryFor(item[1], categories);
            UUID sellerId = sellers.get(index % sellers.size());
            long priceMinor = Math.round(Double.parseDouble(item[4]) * 100);
            String title = index < ITEMS.length ? item[0] : item[0] + " — lot " + (index / ITEMS.length + 1);
            String description = DESCRIPTIONS[index % DESCRIPTIONS.length];
            UUID listingId = UUID.randomUUID();

            if ("AUCTION".equals(item[3])) {
                jdbc.update("""
                        insert into listing (id, seller_id, category_id, title, description, condition, sale_mode,
                            status, version, auction_start_minor, auction_increment_minor, auction_currency,
                            auction_ends_at, published_at, created_at, updated_at)
                        values (?, ?, ?, ?, ?, ?, 'AUCTION', 'ACTIVE', 0, ?, ?, 'EUR', ?, ?, ?, ?)
                        """, listingId, sellerId, categoryId, title, description, item[2], priceMinor,
                        Math.max(500L, priceMinor / 20),
                        java.sql.Timestamp.from(now.plus(Duration.ofDays(3 + index % 7))),
                        java.sql.Timestamp.from(now.minus(Duration.ofHours(index))),
                        java.sql.Timestamp.from(now.minus(Duration.ofHours(index))),
                        java.sql.Timestamp.from(now));
            } else {
                jdbc.update("""
                        insert into listing (id, seller_id, category_id, title, description, condition, sale_mode,
                            status, version, price_amount_minor, price_currency, published_at, created_at, updated_at)
                        values (?, ?, ?, ?, ?, ?, 'FIXED_PRICE', 'ACTIVE', 0, ?, 'EUR', ?, ?, ?)
                        """, listingId, sellerId, categoryId, title, description, item[2], priceMinor,
                        java.sql.Timestamp.from(now.minus(Duration.ofHours(index))),
                        java.sql.Timestamp.from(now.minus(Duration.ofHours(index))),
                        java.sql.Timestamp.from(now));
            }

            attachPhoto(listingId, sellerId, index, 0, true, now);
            if (index % 3 == 0) {
                attachPhoto(listingId, sellerId, index, 1, false, now);
            }
            created += 1;
        }
        log.info("Demo catalogue seed created {} published listings", created);
    }

    /**
     * Local storage is in memory, so restarting it empties the bucket while the rows survive.
     * Rewrite the tiles the rows still point at rather than leaving blank cards behind.
     */
    private void repairMissingObjects() {
        List<String> keys = jdbc.queryForList(
                "select object_key from media_upload where object_key like 'demo/%'", String.class);
        int repaired = 0;
        for (String key : keys) {
            if (storage.read(key).isPresent()) {
                continue;
            }
            try {
                storage.put(key, tile(Math.floorMod(key.hashCode(), 8)), "image/png");
                repaired += 1;
            } catch (RuntimeException failure) {
                log.warn("Could not restore {}: {}", key, failure.getMessage());
            }
        }
        if (repaired > 0) {
            log.info("Restored {} demo images that were missing from storage", repaired);
        }
    }

    private List<UUID> ensureSellers() {
        return SELLERS.stream()
                .map(name -> ensureUser(name, "demo." + name.toLowerCase().replace(' ', '.') + "@example.test",
                        CITIES.get(SELLERS.indexOf(name))))
                .toList();
    }

    private void ensureStaff() {
        UUID adminId = null;
        for (String[] member : STAFF) {
            UUID id = ensureUser(member[0], member[1], member[3]);
            jdbc.update("insert into user_role (user_id, role, granted_by) values (?, ?, ?) on conflict do nothing",
                    id, member[2], adminId);
            if ("ADMIN".equals(member[2])) {
                adminId = id;
            }
            log.info("Demo staff account ready: {} ({})", member[1], member[2]);
        }
    }

    private UUID ensureUser(String displayName, String email, String city) {
        List<UUID> existing = jdbc.queryForList("select id from app_user where email = ?", UUID.class, email);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into app_user (id, email, password_hash, display_name, city, status,
                    email_verified_at, created_at, updated_at)
                values (?, ?, ?, ?, ?, 'ACTIVE', now(), now(), now())
                """, id, email, passwordHasher.hash(DEMO_PASSWORD), displayName, city);
        return id;
    }

    private UUID categoryFor(String name, List<UUID> categories) {
        List<UUID> match = jdbc.queryForList(
                "select id from category where name = ? or slug = ?", UUID.class, name, name.toLowerCase());
        return match.isEmpty() ? categories.get(Math.floorMod(name.hashCode(), categories.size())) : match.get(0);
    }

    private void attachPhoto(UUID listingId, UUID ownerId, int seed, int position, boolean primary, Instant now) {
        UUID mediaId = UUID.randomUUID();
        String objectKey = "demo/" + listingId + "/" + position + ".png";
        byte[] png = tile(seed * 37 + position * 11);
        try {
            storage.put(objectKey, png, "image/png");
        } catch (RuntimeException failure) {
            log.warn("Demo seed could not store {}: {}", objectKey, failure.getMessage());
            return;
        }
        jdbc.update("""
                insert into media_upload (id, owner_id, object_key, content_type, declared_size, actual_size,
                    width, height, status, listing_id, created_at, completed_at)
                values (?, ?, ?, 'image/png', ?, ?, ?, ?, 'READY', ?, ?, ?)
                """, mediaId, ownerId, objectKey, (long) png.length, (long) png.length, WIDTH, HEIGHT,
                listingId, java.sql.Timestamp.from(now), java.sql.Timestamp.from(now));
        jdbc.update("""
                insert into listing_image (listing_id, media_id, position, is_primary)
                values (?, ?, ?, ?)
                """, listingId, mediaId, position, primary);
    }

    /** A warm two-tone tile: cheap to draw, always a valid PNG, and distinct per listing. */
    static byte[] tile(int hueSeed) {
        int[] palette = {0xC97B4A, 0x9A6B4F, 0x6E8B74, 0x7B7FA8, 0xA8796B, 0x8A7F5C, 0xB08A5A, 0x6F8F94};
        int base = palette[Math.floorMod(hueSeed, palette.length)];
        int light = mix(base, 0xFFFFFF, 0.55);
        int dark = mix(base, 0x000000, 0.25);

        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        for (int y = 0; y < HEIGHT; y += 1) {
            raw.write(0);
            int rowColour = mix(light, dark, (double) y / HEIGHT);
            for (int x = 0; x < WIDTH; x += 1) {
                double band = Math.abs(Math.sin((x + hueSeed * 13) / 90.0));
                int colour = mix(rowColour, base, 0.35 * band);
                raw.write((colour >> 16) & 0xFF);
                raw.write((colour >> 8) & 0xFF);
                raw.write(colour & 0xFF);
            }
        }
        byte[] compressed = deflate(raw.toByteArray());
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        png.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        ByteArrayOutputStream header = new ByteArrayOutputStream();
        writeInt(header, WIDTH);
        writeInt(header, HEIGHT);
        header.writeBytes(new byte[] {8, 2, 0, 0, 0});
        chunk(png, "IHDR", header.toByteArray());
        chunk(png, "IDAT", compressed);
        chunk(png, "IEND", new byte[0]);
        return png.toByteArray();
    }

    private static int mix(int a, int b, double weight) {
        int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - weight) + ((b >> 16) & 0xFF) * weight);
        int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - weight) + ((b >> 8) & 0xFF) * weight);
        int bl = (int) Math.round((a & 0xFF) * (1 - weight) + (b & 0xFF) * weight);
        return (r << 16) | (g << 8) | bl;
    }

    private static byte[] deflate(byte[] input) {
        Deflater deflater = new Deflater(Deflater.BEST_SPEED);
        deflater.setInput(input);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        while (!deflater.finished()) {
            out.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        writeInt(out, data.length);
        out.writeBytes(typeBytes);
        out.writeBytes(data);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        writeInt(out, (int) crc.getValue());
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write((value >> 24) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write(value & 0xFF);
    }
}
