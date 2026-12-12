package com.auction.storage;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Đọc/ghi dữ liệu đối tượng ra file nhị phân.
 * Ghi qua file tạm (.tmp) rồi mới đổi tên để tránh hỏng file nếu ứng dụng tắt đột ngột.
 */
public class FileStorageService {

    /**
     * Lưu toàn bộ snapshot (người dùng, phiên đấu giá, giao dịch) ra file.
     */
    public void saveSnapshot(AuctionDataSnapshot snapshot, File file) throws IOException {
        writeObjectSafely(snapshot, file);
    }

    /**
     * Nạp snapshot từ file.
     */
    public AuctionDataSnapshot loadSnapshot(File file) throws IOException, ClassNotFoundException {
        return readObjectSafely(file, AuctionDataSnapshot.class);
    }

    /**
     * Kiểm tra file dữ liệu có tồn tại và khác rỗng hay không.
     */
    public boolean exists(File file) {
        return file != null && file.exists() && file.isFile() && file.length() > 0;
    }

    /**
     * Xóa file dữ liệu.
     */
    public boolean delete(File file) {
        if (file != null && file.exists()) {
            return file.delete();
        }
        return false;
    }

    /**
     * Ghi ra file .tmp trước rồi di chuyển đè lên file đích để tránh hỏng dữ liệu giữa chừng.
     */
    private void writeObjectSafely(Object object, File targetFile) throws IOException {
        if (targetFile == null) {
            throw new IllegalArgumentException("Target file must not be null");
        }

        File parentDir = targetFile.getParentFile();
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs();
        }

        File tempFile = new File(targetFile.getAbsolutePath() + ".tmp");
        try {
            try (ObjectOutputStream oos = new ObjectOutputStream(
                    new BufferedOutputStream(new FileOutputStream(tempFile)))) {
                oos.writeObject(object);
                oos.flush();
            }

            Path source = tempFile.toPath();
            Path target = targetFile.toPath();
            try {
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException e) {
            if (tempFile.exists()) {
                tempFile.delete();
            }
            throw e;
        }
    }

    /**
     * Đọc đối tượng từ file và kiểm tra đúng kiểu dữ liệu mong đợi.
     */
    private <T> T readObjectSafely(File file, Class<T> clazz) throws IOException, ClassNotFoundException {
        if (file == null || !file.exists()) {
            throw new IOException("File does not exist: " + (file != null ? file.getPath() : "null"));
        }

        try (ObjectInputStream ois = new ObjectInputStream(
                new BufferedInputStream(new FileInputStream(file)))) {
            Object obj = ois.readObject();
            if (clazz.isInstance(obj)) {
                return clazz.cast(obj);
            }
            throw new IOException(String.format("Expected object of type %s but found %s in %s",
                    clazz.getName(), obj != null ? obj.getClass().getName() : "null", file.getName()));
        }
    }
}
