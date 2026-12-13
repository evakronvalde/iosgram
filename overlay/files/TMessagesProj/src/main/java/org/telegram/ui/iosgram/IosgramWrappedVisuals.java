package org.telegram.ui.iosgram;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.text.TextUtils;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.UserConfig;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicIntegerArray;

/** Openverse CC0/PDM/CC-BY provider with real byte/pixel guards, local cache and export provenance. */
public final class IosgramWrappedVisuals {
    private static final String API = "https://api.openverse.org/v1/images/";
    private static final int MAX_JSON_BYTES = 768 * 1024;
    private static final int MAX_IMAGE_BYTES = 12 * 1024 * 1024;
    private static final long MAX_CACHE_BYTES = 160L * 1024 * 1024;
    private static final Set<String> LICENSES = new HashSet<>(Arrays.asList("cc0", "pdm", "by"));
    private static final Set<String> MIMES = new HashSet<>(Arrays.asList("image/jpeg", "image/png", "image/webp"));
    private static volatile long openverseBackoffUntil;
    private static final Object FLIGHT_LOCK = new Object();
    private static final AtomicIntegerArray GENERATIONS = new AtomicIntegerArray(UserConfig.MAX_ACCOUNT_COUNT);
    private static final Map<String, List<Callback>> VISUAL_FLIGHTS = new HashMap<>();

    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "iosgram-wrapped-visual");
        t.setDaemon(true); t.setPriority(Thread.NORM_PRIORITY - 1); return t;
    });
    private static final LruCache<String, Bitmap> BITMAPS = new LruCache<String, Bitmap>(16 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
    };

    private IosgramWrappedVisuals() {}

    public interface Callback { void onAsset(Asset asset, Bitmap bitmap); }

    public static final class Asset {
        public int account = -1;
        public String key = "";
        public String provider = "";
        public String providerId = "";
        public String title = "";
        public String directUrl = "";
        public String landingUrl = "";
        public String creator = "";
        public String creatorUrl = "";
        public String license = "";
        public String licenseVersion = "";
        public String licenseUrl = "";
        public String changesNotice = "";
        public String localFile = "";
        public int width, height;
        public long perceptualHash;
        public String query = "";

        public boolean isUsable() {
            return !TextUtils.isEmpty(localFile) && new File(localFile).isFile() && new File(localFile).length() > 512;
        }

        public String compactCredit() {
            if ("local".equals(provider)) return IosgramConfig.isRussian() ? "Личный кадр" : "Personal photo";
            if ("procedural".equals(provider)) return "Crystalline Atlas";
            String by = TextUtils.isEmpty(creator) ? "Openverse" : creator;
            return by + " · " + licenseLabel();
        }

        public String licenseLabel() {
            if ("by".equals(license)) return "CC BY" + (licenseVersion.isEmpty() ? "" : " " + licenseVersion);
            if ("cc0".equals(license)) return "CC0" + (licenseVersion.isEmpty() ? "" : " " + licenseVersion);
            if ("pdm".equals(license)) return "Public Domain Mark" + (licenseVersion.isEmpty() ? "" : " " + licenseVersion);
            return license.toUpperCase(Locale.ROOT);
        }

        public IosgramWrappedCredits.Entry creditEntry() {
            return new IosgramWrappedCredits.Entry(provider + ":" + providerId, title, creator, creatorUrl,
                licenseLabel(), licenseUrl, landingUrl, changesNotice);
        }

        public String fullAttribution(boolean ru) {
            if ("local".equals(provider) || "procedural".equals(provider)) return compactCredit();
            return creditEntry().full(ru);
        }

        public String toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("account", account); o.put("key", key); o.put("provider", provider); o.put("providerId", providerId);
                o.put("title", title); o.put("directUrl", directUrl); o.put("landingUrl", landingUrl);
                o.put("creator", creator); o.put("creatorUrl", creatorUrl); o.put("license", license);
                o.put("licenseVersion", licenseVersion); o.put("licenseUrl", licenseUrl);
                o.put("changesNotice", changesNotice); o.put("localFile", localFile);
                o.put("width", width); o.put("height", height); o.put("phash", perceptualHash); o.put("query", query);
                return o.toString();
            } catch (Throwable ignore) { return ""; }
        }

        public static Asset forAccount(int account, String raw) {
            Asset a = fromJson(raw); if (a != null) a.account = account; return a;
        }

        public static Asset fromJson(String raw) {
            try {
                if (TextUtils.isEmpty(raw)) return null;
                JSONObject o = new JSONObject(raw);
                Asset a = new Asset();
                a.account = o.optInt("account", -1);
                a.key = o.optString("key"); a.provider = o.optString("provider"); a.providerId = o.optString("providerId");
                a.title = o.optString("title"); a.directUrl = o.optString("directUrl"); a.landingUrl = o.optString("landingUrl");
                a.creator = o.optString("creator"); a.creatorUrl = o.optString("creatorUrl"); a.license = o.optString("license");
                a.licenseVersion = o.optString("licenseVersion"); a.licenseUrl = o.optString("licenseUrl");
                a.changesNotice = o.optString("changesNotice"); a.localFile = o.optString("localFile");
                a.width = o.optInt("width"); a.height = o.optInt("height"); a.perceptualHash = o.optLong("phash");
                a.query = o.optString("query");
                return a.isUsable() ? a : null;
            } catch (Throwable ignore) { return null; }
        }
    }

    private static final class Candidate {
        Asset asset;
        int declaredWidth, declaredHeight;
        int rank;
        JSONArray tags;
    }

    public static void prefetchAsync(int account, List<IosgramWrappedDeck.Slide> slides) {
        if (slides == null) return;
        for (IosgramWrappedDeck.Slide slide : slides) {
            if (slide != null && slide.visual != null && !slide.visual.queries.isEmpty()) resolveAsync(account, slide.visual, 0, null);
        }
    }

    /** Returns a cached bitmap immediately through the callback, otherwise resolves off the UI thread. */
    public static void resolveAsync(final int account, IosgramWrappedDeck.Visual visual, int alternative, Callback callback) {
        if (account < 0 || account >= GENERATIONS.length()) { deliver(callback, null, null); return; }
        if (visual == null) { deliver(callback, null, null); return; }
        final int generation = GENERATIONS.get(account);
        final int storeGeneration = IosgramWrappedStore.accountGeneration(account);
        final String key = visual.key + ":" + Math.max(0, alternative);
        final String memoryKey = account + ":" + key, flightKey = memoryKey;
        Bitmap memory = BITMAPS.get(memoryKey);
        if (memory != null && !memory.isRecycled()) {
            Asset cachedMeta = Asset.forAccount(account, IosgramWrappedStore.getInstance(account).getVisualAssetIfCurrent(key, storeGeneration));
            if (cachedMeta != null && isCurrent(account, generation, storeGeneration)) {
                deliver(callback, cachedMeta, memory, account, generation, storeGeneration); return;
            }
        }
        final List<Callback> waiters;
        synchronized (FLIGHT_LOCK) {
            List<Callback> existing = VISUAL_FLIGHTS.get(flightKey);
            if (existing != null) { if (callback != null) existing.add(callback); return; }
            waiters = new ArrayList<>(); if (callback != null) waiters.add(callback);
            VISUAL_FLIGHTS.put(flightKey, waiters);
        }
        POOL.execute(() -> {
            if (!isCurrent(account, generation, storeGeneration)) {
                finishFlight(flightKey, waiters, account, generation, storeGeneration, null, null); return;
            }
            Asset resultAsset = null; Bitmap resultBitmap = null;
            try {
                IosgramWrappedStore store = IosgramWrappedStore.getInstance(account);
                Asset cached = Asset.forAccount(account, store.getVisualAssetIfCurrent(key, storeGeneration));
                if (cached != null) {
                    Bitmap decoded = decodeFile(new File(cached.localFile), 1800);
                    if (decoded != null) {
                        synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
                            if (isCurrent(account, generation, storeGeneration) && cached.isUsable()) {
                                BITMAPS.put(memoryKey, decoded); resultAsset = cached; resultBitmap = decoded;
                            } else decoded.recycle();
                        }
                        return;
                    }
                }
                Set<Long> hashes = new HashSet<>();
                List<String> queries = new ArrayList<>();
                queries.addAll(IosgramWrappedSanitizer.cleanQueries(visual.queries, 3));
                queries.addAll(IosgramWrappedSanitizer.cleanQueries(visual.fallbackQueries, 3));
                int wanted = Math.min(3, Math.max(0, alternative)), seen = 0, attempt = 0;
                for (String query : queries) {
                    if (!isCurrent(account, generation, storeGeneration)) return;
                    List<Candidate> candidates;
                    try { candidates = search(query); } catch (Throwable e) { continue; }
                    for (Candidate candidate : candidates) {
                        if (!isCurrent(account, generation, storeGeneration) || attempt++ >= 10) break;
                        File dir = cacheDir(account);
                        File target = new File(dir, IosgramWrappedSanitizer.sha256(candidate.asset.directUrl) + ".jpg");
                        File temp = null; Bitmap bitmap = null; boolean published = false;
                        try {
                            File source = target;
                            if (!target.isFile()) {
                                temp = new File(dir, target.getName() + "." + System.nanoTime() + ".tmp");
                                downloadAndValidate(candidate.asset.directUrl, temp, account, generation);
                                source = temp;
                            }
                            if (!isCurrent(account, generation, storeGeneration)) return;
                            bitmap = decodeFile(source, 1800);
                            if (bitmap == null) {
                                if (temp == null && isCurrent(account, generation, storeGeneration)) target.delete();
                                continue;
                            }
                            long hash = averageHash(bitmap);
                            if (!hashes.add(hash) || seen++ < wanted) continue;
                            Asset asset = candidate.asset;
                            asset.account = account; asset.key = key; asset.width = bitmap.getWidth(); asset.height = bitmap.getHeight();
                            asset.perceptualHash = hash; asset.query = query;
                            asset.changesNotice = IosgramConfig.isRussian()
                                ? "кадрирование под сцену, цветовой слой и JPEG-компрессия"
                                : "scene crop, color overlay and JPEG compression";
                            synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
                                if (!isCurrent(account, generation, storeGeneration)) return;
                                boolean moved = false;
                                if (temp != null) {
                                    if (target.isFile()) { temp.delete(); temp = null; }
                                    else {
                                        if (!temp.renameTo(target)) { copy(temp, target); temp.delete(); }
                                        temp = null; moved = true;
                                    }
                                }
                                asset.localFile = target.getAbsolutePath();
                                if (!store.putVisualAssetIfCurrent(key, asset.toJson(), storeGeneration)) {
                                    if (moved) target.delete();
                                    return;
                                }
                                BITMAPS.put(memoryKey, bitmap);
                                BITMAPS.put("asset:" + asset.localFile, bitmap);
                                trimCache(dir);
                                resultAsset = asset; resultBitmap = bitmap; published = true;
                            }
                            return;
                        } catch (Throwable e) {
                            if (temp == null && isCurrent(account, generation, storeGeneration) && target.exists() && target.length() < 512) target.delete();
                        } finally {
                            if (temp != null) temp.delete();
                            if (bitmap != null && !published && !bitmap.isRecycled()) bitmap.recycle();
                        }
                    }
                }
                // Null is a first-class result: live, PNG and Reel keep the same procedural atlas.
            } finally {
                finishFlight(flightKey, waiters, account, generation, storeGeneration, resultAsset, resultBitmap);
            }
        });
    }

    public static Asset cachedAsset(int account, IosgramWrappedDeck.Visual visual, int alternative) {
        if (visual == null || account < 0 || account >= GENERATIONS.length()) return null;
        final int storeGeneration = IosgramWrappedStore.accountGeneration(account);
        return Asset.forAccount(account, IosgramWrappedStore.getInstance(account)
            .getVisualAssetIfCurrent(visual.key + ":" + Math.max(0, alternative), storeGeneration));
    }

    public static Bitmap bitmapForAsset(Asset asset, int maxDimension) {
        if (asset == null || !asset.isUsable()) return null;
        final int account = asset.account;
        final int generation = account >= 0 && account < GENERATIONS.length() ? GENERATIONS.get(account) : -1;
        final int storeGeneration = account >= 0 ? IosgramWrappedStore.accountGeneration(account) : -1;
        if (account >= 0 && !isCurrent(account, generation, storeGeneration)) return null;
        String key = "asset:" + asset.localFile;
        Bitmap cached = BITMAPS.get(key);
        if (cached != null && !cached.isRecycled()) return account < 0 || isCurrent(account, generation, storeGeneration) ? cached : null;
        Bitmap decoded = decodeFile(new File(asset.localFile), maxDimension);
        if (decoded == null) return null;
        if (account < 0) { BITMAPS.put(key, decoded); return decoded; }
        synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
            if (!isCurrent(account, generation, storeGeneration) || !asset.isUsable()) { decoded.recycle(); return null; }
            BITMAPS.put(key, decoded); return decoded;
        }
    }

    /** Worker-thread lookup used by PNG/Reel. Never performs network I/O during export. */
    public static Bitmap cachedBitmap(int account, IosgramWrappedDeck.Visual visual, int alternative) {
        if (visual == null || account < 0 || account >= GENERATIONS.length()) return null;
        int generation = GENERATIONS.get(account), storeGeneration = IosgramWrappedStore.accountGeneration(account);
        String key = visual.key + ":" + Math.max(0, alternative), memoryKey = account + ":" + key;
        Bitmap b = BITMAPS.get(memoryKey);
        if (b != null && !b.isRecycled()) return isCurrent(account, generation, storeGeneration) ? b : null;
        Asset a = cachedAsset(account, visual, alternative);
        if (a == null) return null;
        b = decodeFile(new File(a.localFile), 2200);
        if (b == null) return null;
        synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
            if (!isCurrent(account, generation, storeGeneration) || !a.isUsable()) { b.recycle(); return null; }
            BITMAPS.put(memoryKey, b); return b;
        }
    }

    /** Imports a persistable picker URI into account-scoped bounded storage; no source path is sent anywhere. */
    public static Asset importUserPhotoBlocking(final int account, ContentResolver resolver, Uri uri, String slotId) throws Exception {
        if (account < 0 || account >= GENERATIONS.length() || resolver == null || uri == null) throw new IllegalArgumentException("photo_missing");
        final int generation = GENERATIONS.get(account), storeGeneration = IosgramWrappedStore.accountGeneration(account);
        byte[] bytes;
        try (InputStream in = resolver.openInputStream(uri)) { bytes = readBytes(in, MAX_IMAGE_BYTES); }
        File dir = cacheDir(account), temp = new File(dir, "import_" + System.nanoTime() + ".tmp");
        Bitmap bitmap = null; boolean published = false;
        try {
            decodeValidateAndWrite(bytes, temp);
            bitmap = decodeFile(temp, 1800);
            if (bitmap == null) throw new IllegalArgumentException("photo_decode");
            File target = new File(dir, "personal_" + IosgramWrappedSanitizer.sha256(slotId) + ".jpg");
            Asset a = new Asset();
            a.account = account; a.key = slotId + ":personal"; a.provider = "local"; a.providerId = "personal";
            a.title = IosgramConfig.isRussian() ? "Личный кадр" : "Personal photo";
            a.license = "user-owned"; a.localFile = target.getAbsolutePath();
            a.width = bitmap.getWidth(); a.height = bitmap.getHeight(); a.perceptualHash = averageHash(bitmap);
            a.changesNotice = IosgramConfig.isRussian() ? "кадрирование и цветовой слой" : "scene crop and color overlay";
            synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
                if (!isCurrent(account, generation, storeGeneration)) throw new IOException("stale_account_generation");
                if (!temp.renameTo(target)) { copy(temp, target); temp.delete(); }
                if (!IosgramWrappedStore.getInstance(account).putVisualAssetIfCurrent(a.key, a.toJson(), storeGeneration)) {
                    target.delete(); throw new IOException("stale_account_generation");
                }
                BITMAPS.put(account + ":" + a.key, bitmap); BITMAPS.put("asset:" + a.localFile, bitmap);
                trimCache(dir); published = true; return a;
            }
        } finally {
            if (temp.exists()) temp.delete();
            if (bitmap != null && !published && !bitmap.isRecycled()) bitmap.recycle();
        }
    }

    private static List<Candidate> search(String query) throws Exception {
        if (openverseBackoffUntil > System.currentTimeMillis()) return Collections.emptyList();
        String url = API + "?q=" + URLEncoder.encode(query, "UTF-8")
            + "&license=cc0,pdm,by&page_size=12&extension=jpg,png,webp";
        try {
            Map<String, String> headers = new HashMap<>();
            headers.put("Accept", "application/json");
            headers.put("User-Agent", "iOSgram-Wrapped/2 (personal Openverse client)");
            headers.put("Cache-Control", "no-cache");
            IosgramPublicHttp.Response response = IosgramPublicHttp.get(url, headers, 12_000, MAX_JSON_BYTES);
            int code = response.status;
            if (code == 429) {
                int retry = 600;
                try { retry = Math.max(30, Math.min(3600, Integer.parseInt(response.header("Retry-After")))); } catch (Throwable ignore) {}
                openverseBackoffUntil = System.currentTimeMillis() + retry * 1000L;
                return Collections.emptyList();
            }
            if ("0".equals(response.header("X-RateLimit-Remaining"))) openverseBackoffUntil = System.currentTimeMillis() + 60_000L;
            if (code != 200 || !safeHttps(response.url)) return Collections.emptyList();
            String body = response.utf8();
            JSONObject root = new JSONObject(body);
            JSONArray results = root.optJSONArray("results");
            List<Candidate> out = new ArrayList<>();
            if (results == null) return out;
            for (int i = 0; i < results.length(); i++) {
                JSONObject r = results.optJSONObject(i);
                if (r == null || r.optBoolean("mature", false)) continue;
                String license = r.optString("license").toLowerCase(Locale.ROOT);
                String direct = r.optString("url"), landing = r.optString("foreign_landing_url");
                if (!LICENSES.contains(license) || !safeHttps(direct) || !safeHttps(landing)) continue;
                int w = r.optInt("width"), h = r.optInt("height");
                // Openverse may omit dimensions; the downloaded bytes remain authoritative.
                if ((w > 0 && w < 700) || (h > 0 && h < 700) || (long) w * h > 60_000_000L) continue;
                Candidate candidate = new Candidate();
                Asset a = new Asset();
                a.provider = "openverse"; a.providerId = r.optString("id");
                a.title = clip(r.optString("title"), 140); a.directUrl = direct; a.landingUrl = landing;
                a.creator = clip(r.optString("creator"), 100); a.creatorUrl = safeOptionalHttps(r.optString("creator_url"));
                a.license = license; a.licenseVersion = clip(r.optString("license_version"), 12);
                a.licenseUrl = safeOptionalHttps(r.optString("license_url"));
                if (a.licenseUrl.isEmpty()) a.licenseUrl = canonicalLicenseUrl(license, a.licenseVersion);
                candidate.asset = a; candidate.declaredWidth = w; candidate.declaredHeight = h; candidate.tags = r.optJSONArray("tags");
                double ratio = h > 0 && w > 0 ? (double) h / w : 1.2;
                int portrait = ratio >= 1.15 && ratio <= 2.2 ? 30 : (ratio >= 0.8 ? 12 : 0);
                int pixels = w > 0 && h > 0 ? Math.min(25, (w * h) / 250_000) : 5;
                int tagMatches = 0;
                if (candidate.tags != null) {
                    for (int t = 0; t < Math.min(20, candidate.tags.length()); t++) {
                        String name = candidate.tags.optJSONObject(t) != null ? candidate.tags.optJSONObject(t).optString("name") : "";
                        for (String word : query.split(" ")) if (name.toLowerCase(Locale.ROOT).contains(word)) { tagMatches++; break; }
                    }
                }
                candidate.rank = portrait + pixels + Math.min(20, tagMatches * 5);
                out.add(candidate);
            }
            Collections.sort(out, new Comparator<Candidate>() {
                @Override public int compare(Candidate a, Candidate b) {
                    int rank = Integer.compare(b.rank, a.rank);
                    return rank != 0 ? rank : a.asset.providerId.compareTo(b.asset.providerId);
                }
            });
            return out;
        } catch (IOException e) { throw e; }
    }

    private static void downloadAndValidate(String url, File temp, int account, int generation) throws Exception {
        if (!safeHttps(url)) throw new IllegalArgumentException("unsafe_image_url");
        try {
            if (!isCurrent(account, generation)) throw new IOException("stale_account_generation");
            Map<String, String> headers = new HashMap<>();
            headers.put("Accept", "image/webp,image/png,image/jpeg;q=0.9,*/*;q=0.1");
            headers.put("User-Agent", "iOSgram-Wrapped/2 (Android)");
            IosgramPublicHttp.Response response = IosgramPublicHttp.get(url, headers, 18_000, MAX_IMAGE_BYTES);
            if (response.status != 200 || !safeHttps(response.url)) throw new IllegalArgumentException("image_http");
            byte[] bytes = response.body;
            if (bytes.length > MAX_IMAGE_BYTES) throw new IllegalArgumentException("image_too_large");
            if (!isCurrent(account, generation)) throw new IOException("stale_account_generation");
            decodeValidateAndWrite(bytes, temp);
        } finally {
            if (!isCurrent(account, generation) && temp.exists()) temp.delete();
        }
    }

    private static void decodeValidateAndWrite(byte[] bytes, File target) throws Exception {
        if (bytes.length < 512 || !knownMagic(bytes)) throw new IllegalArgumentException("image_magic");
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        String mime = bounds.outMimeType != null ? bounds.outMimeType.toLowerCase(Locale.ROOT) : "";
        if (!MIMES.contains(mime) || bounds.outWidth < 640 || bounds.outHeight < 640
            || bounds.outWidth > 8192 || bounds.outHeight > 8192 || (long) bounds.outWidth * bounds.outHeight > 40_000_000L) {
            throw new IllegalArgumentException("image_bounds");
        }
        int sample = 1;
        while (bounds.outWidth / sample > 2000 || bounds.outHeight / sample > 2400) sample *= 2;
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample; opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        if (bitmap == null || bitmap.getWidth() < 320 || bitmap.getHeight() < 320) throw new IllegalArgumentException("image_decode");
        try {
            bitmap = normalizeExif(bitmap, new ExifInterface(new ByteArrayInputStream(bytes)));
            try (FileOutputStream out = new FileOutputStream(target)) {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 91, out)) throw new IllegalArgumentException("image_encode");
                out.getFD().sync();
            }
        } finally { bitmap.recycle(); }
    }

    private static Bitmap decodeFile(File file, int maxDimension) {
        try {
            if (file == null || !file.isFile() || file.length() > MAX_IMAGE_BYTES) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options(); opts.inSampleSize = sample; opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            if (bitmap == null) return null;
            return normalizeExif(bitmap, new ExifInterface(file.getAbsolutePath()));
        } catch (Throwable e) { return null; }
    }

    private static Bitmap normalizeExif(Bitmap bitmap, ExifInterface exif) {
        int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
        if (orientation == ExifInterface.ORIENTATION_NORMAL || orientation == ExifInterface.ORIENTATION_UNDEFINED) return bitmap;
        Matrix m = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: m.setScale(-1f, 1f); break;
            case ExifInterface.ORIENTATION_ROTATE_180: m.setRotate(180f); break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL: m.setRotate(180f); m.postScale(-1f, 1f); break;
            case ExifInterface.ORIENTATION_TRANSPOSE: m.setRotate(90f); m.postScale(-1f, 1f); break;
            case ExifInterface.ORIENTATION_ROTATE_90: m.setRotate(90f); break;
            case ExifInterface.ORIENTATION_TRANSVERSE: m.setRotate(-90f); m.postScale(-1f, 1f); break;
            case ExifInterface.ORIENTATION_ROTATE_270: m.setRotate(-90f); break;
            default: return bitmap;
        }
        Bitmap transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), m, true);
        if (transformed != bitmap) bitmap.recycle();
        return transformed;
    }

    private static long averageHash(Bitmap source) {
        Bitmap small = Bitmap.createScaledBitmap(source, 8, 8, true);
        int[] pixels = new int[64]; small.getPixels(pixels, 0, 8, 0, 0, 8, 8);
        if (small != source) small.recycle();
        long sum = 0; int[] gray = new int[64];
        for (int i = 0; i < 64; i++) {
            int p = pixels[i];
            gray[i] = ((p >> 16 & 0xff) * 299 + (p >> 8 & 0xff) * 587 + (p & 0xff) * 114) / 1000;
            sum += gray[i];
        }
        long mean = sum / 64, hash = 0;
        for (int i = 0; i < 64; i++) if (gray[i] >= mean) hash |= 1L << i;
        return hash;
    }

    private static boolean knownMagic(byte[] b) {
        if (b.length < 12) return false;
        if ((b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff) return true;
        if ((b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return true;
        return b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private static boolean isCurrent(int account, int generation) {
        return account >= 0 && account < GENERATIONS.length() && GENERATIONS.get(account) == generation;
    }

    private static boolean isCurrent(int account, int generation, int storeGeneration) {
        return isCurrent(account, generation) && IosgramWrappedStore.accountGeneration(account) == storeGeneration;
    }

    private static void finishFlight(String flightKey, List<Callback> waiters, int account, int generation, int storeGeneration,
                                     Asset asset, Bitmap bitmap) {
        List<Callback> callbacks = null;
        synchronized (FLIGHT_LOCK) {
            if (VISUAL_FLIGHTS.get(flightKey) == waiters) callbacks = VISUAL_FLIGHTS.remove(flightKey);
        }
        if (callbacks != null && isCurrent(account, generation, storeGeneration)) {
            for (Callback waiter : callbacks) deliver(waiter, asset, bitmap, account, generation, storeGeneration);
        }
        // Never recycle a shared/cache-published bitmap here: a Canvas/export may still hold its reference.
    }

    /** Invalidates callbacks/work before deleting this account's visual cache; a new login gets a fresh generation. */
    public static void clearAccount(final int account) {
        if (account < 0 || account >= GENERATIONS.length()) return;
        synchronized (IosgramWrappedStore.accountLifecycleLock(account)) {
            GENERATIONS.incrementAndGet(account);
            synchronized (FLIGHT_LOCK) {
                java.util.Iterator<String> it = VISUAL_FLIGHTS.keySet().iterator();
                String prefix = account + ":";
                while (it.hasNext()) if (it.next().startsWith(prefix)) it.remove();
            }
            File dir = cacheDir(account);
            String visualPrefix = account + ":", assetPrefix = "asset:" + dir.getAbsolutePath() + File.separator;
            for (Map.Entry<String, Bitmap> entry : BITMAPS.snapshot().entrySet()) {
                String key = entry.getKey();
                if (key.startsWith(visualPrefix) || key.startsWith(assetPrefix)) BITMAPS.remove(key);
            }
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) if (f.isFile()) f.delete();
        }
    }

    private static boolean safeHttps(String raw) {
        return !IosgramPublicUrlPolicy.normalizeHttps(raw).isEmpty();
    }

    private static String safeOptionalHttps(String raw) { return safeHttps(raw) ? raw : ""; }

    private static String canonicalLicenseUrl(String license, String version) {
        String v = TextUtils.isEmpty(version) ? "4.0" : version;
        if ("by".equals(license)) return "https://creativecommons.org/licenses/by/" + v + "/";
        if ("cc0".equals(license)) return "https://creativecommons.org/publicdomain/zero/" + (TextUtils.isEmpty(version) ? "1.0" : version) + "/";
        if ("pdm".equals(license)) return "https://creativecommons.org/publicdomain/mark/" + (TextUtils.isEmpty(version) ? "1.0" : version) + "/";
        return "";
    }

    private static byte[] readBytes(InputStream raw, int max) throws Exception {
        if (raw == null) throw new IllegalArgumentException("empty_stream");
        try (InputStream in = new BufferedInputStream(raw)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) {
                if (out.size() + n > max) throw new IllegalArgumentException("response_too_large");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private static void copy(File from, File to) throws Exception {
        try (InputStream in = new FileInputStream(from); FileOutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.getFD().sync();
        }
    }

    private static File cacheDir(int account) {
        File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "iosgram_wrapped_visuals_" + account);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static void trimCache(File dir) {
        try {
            File[] files = dir.listFiles(); if (files == null) return;
            Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            long total = 0;
            for (File f : files) {
                if (!f.isFile() || f.getName().startsWith("personal_")) continue;
                if (f.getName().endsWith(".tmp")) { f.delete(); continue; }
                total += f.length();
                if (total > MAX_CACHE_BYTES) f.delete();
            }
        } catch (Throwable e) { FileLog.e(e); }
    }

    private static String clip(String s, int max) {
        if (s == null) return "";
        String clean = s.replaceAll("[\\p{Cc}\\p{Cf}]+", " ").replaceAll("\\s+", " ").trim();
        return clean.length() <= max ? clean : clean.substring(0, max - 1) + "…";
    }

    private static void deliver(Callback callback, Asset asset, Bitmap bitmap) {
        if (callback != null) AndroidUtilities.runOnUIThread(() -> callback.onAsset(asset, bitmap));
    }

    private static void deliver(Callback callback, Asset asset, Bitmap bitmap,
                                int account, int generation, int storeGeneration) {
        if (callback == null) return;
        AndroidUtilities.runOnUIThread(() -> {
            if (isCurrent(account, generation, storeGeneration)) callback.onAsset(asset, bitmap);
        });
    }
}
