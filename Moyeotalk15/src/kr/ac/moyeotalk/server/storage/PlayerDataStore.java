package kr.ac.moyeotalk.server.storage;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

/** 사용자 데이터를 파일에 저장하고 불러오는 클래스 */
public class PlayerDataStore {

    private final Path filePath;
    private final Properties data = new Properties();

    public PlayerDataStore() {
        this(Paths.get("data", "players.properties"));
    }

    public PlayerDataStore(Path filePath) {
        this.filePath = filePath;
        load();
    }

    private synchronized void load() {

        if (!Files.exists(filePath)) {
            return;
        }

        try (Reader reader = Files.newBufferedReader(filePath)) {

            data.load(reader);

            System.out.println("[저장소] 사용자 데이터 불러오기 완료");

        } catch (IOException e) {
            throw new UncheckedIOException(
                    "사용자 데이터 불러오기 실패", e);
        }
    }

    private synchronized void save() {

        Path target = filePath.toAbsolutePath();
        Path temp = null;

        try {
            Files.createDirectories(target.getParent());

            // 기존 파일을 덮어쓰다가 내용이 유실되지 않도록 같은 디렉터리에 임시 파일을 먼저 완성한다.
            temp = Files.createTempFile(
                    target.getParent(), "players-", ".tmp");

            try (Writer writer = Files.newBufferedWriter(temp)) {
                data.store(writer, "Moyeotalk Player Data");
            }

            try {
                Files.move(temp, target,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);

            } catch (AtomicMoveNotSupportedException e) {

                Files.move(temp, target,
                        StandardCopyOption.REPLACE_EXISTING);
            }

        } catch (IOException e) {
            throw new UncheckedIOException(
                    "사용자 데이터 저장 실패", e);

        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                }
            }
        }
    }

    public synchronized String getString(
            String key, String defaultValue) {

        return data.getProperty(key, defaultValue);
    }

    public synchronized int getInt(
            String key, int defaultValue) {

        String value = data.getProperty(key);

        if (value == null) {
            return defaultValue;
        }

        return Integer.parseInt(value);
    }

    public synchronized void setString(
            String key, String value) {

        String previous = data.getProperty(key);
        data.setProperty(key, value);

        try {
            save();
        } catch (RuntimeException e) {

            if (previous == null) {
                data.remove(key);
            } else {
                data.setProperty(key, previous);
            }

            throw e;
        }
    }

    public synchronized void setInt(
            String key, int value) {

        setString(key, String.valueOf(value));
    }
    public synchronized void setAll(Properties updates) {

        // 파일 저장에 실패하면 잔액과 구매 내역 등 함께 변경한 값을 메모리에서도 모두 되돌린다.
        Properties backup = new Properties();
        backup.putAll(data);

        try {
            data.putAll(updates);
            save();

        } catch (RuntimeException e) {

            data.clear();
            data.putAll(backup);

            throw e;
        }
    }
}