package kr.ac.moyeotalk.server.storage;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

/** 사용자 데이터를 파일에 저장하고 불러오는 클래스 */
public class PlayerDataStore {

    private final Path filePath;
    private final Properties data = new Properties();

    // 기본 저장 파일 경로
    public PlayerDataStore() {
        this(Paths.get("data", "players.properties"));
    }

    public PlayerDataStore(Path filePath) {
        this.filePath = filePath;
        load();
    }

    // 기존 저장 파일 불러오기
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

    // 사용자 데이터를 파일에 저장
    private synchronized void save() {

        Path target = filePath.toAbsolutePath();
        Path temp = null;

        try {
            Files.createDirectories(target.getParent());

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

    // 문자열 데이터 조회
    public synchronized String getString(
            String key, String defaultValue) {

        return data.getProperty(key, defaultValue);
    }

    // 정수 데이터 조회
    public synchronized int getInt(
            String key, int defaultValue) {

        String value = data.getProperty(key);

        if (value == null) {
            return defaultValue;
        }

        return Integer.parseInt(value);
    }

    // 문자열 데이터 저장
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

    // 정수 데이터 저장
    public synchronized void setInt(
            String key, int value) {

        setString(key, String.valueOf(value));
    }
    // 여러 데이터를 한 번에 저장한다.
    public synchronized void setAll(Properties updates) {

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