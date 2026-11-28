package com.my.rnbarsic;

import android.content.Context;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class MotorStorageManager {
    private static final String TAG = "MotorStorageManager";
    private static final String MOTORS_FOLDER = "electric_motors";
    private static final String MOTORS_INDEX_FILE = "motors_index.json";

    private final Context context;
    private final File motorsDir;
    private final Gson gson;
    private ParserLogger logger;

    public MotorStorageManager(Context context) {
        this.context = context.getApplicationContext();
        this.motorsDir = new File(context.getFilesDir(), MOTORS_FOLDER);
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        
        try {
            this.logger = new ParserLogger(context, TAG);
            this.logger.log("MotorStorageManager initialized");
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (!motorsDir.exists()) {
            motorsDir.mkdirs();
            if (logger != null) logger.log("Created motors directory: " + motorsDir.getAbsolutePath());
        }
    }

    // Сохранить двигатель
    public boolean saveMotor(ElectricMotor motor) {
        if (motor == null || motor.getId() == null) {
            if (logger != null) logger.log("Invalid motor data");
            return false;
        }

        try {
            // Создаем папку для двигателя
            File motorFolder = new File(motorsDir, motor.getId());
            if (!motorFolder.exists()) {
                motorFolder.mkdirs();
            }

            // Сохраняем данные в JSON
            File dataFile = new File(motorFolder, "data.json");
            try (FileWriter writer = new FileWriter(dataFile)) {
                gson.toJson(motor, writer);
            }

            // Обновляем индекс
            updateIndex(motor);
            
            if (logger != null) logger.log("Motor saved: " + motor.getBrand() + " (ID: " + motor.getId() + ")");
            return true;
        } catch (IOException e) {
            if (logger != null) logger.logError("Error saving motor", e);
            return false;
        }
    }

    // Получить все двигатели
    public List<ElectricMotor> getAllMotors() {
        List<ElectricMotor> motors = new ArrayList<>();
        File indexFile = new File(motorsDir, MOTORS_INDEX_FILE);

        if (!indexFile.exists()) {
            // Сканируем папки вручную
            scanAllMotors();
            return getAllMotors();
        }

        try (FileReader reader = new FileReader(indexFile)) {
            Type listType = new TypeToken<List<ElectricMotor>>() {}.getType();
            List<ElectricMotor> loaded = gson.fromJson(reader, listType);
            if (loaded != null) {
                motors.addAll(loaded);
            }
        } catch (Exception e) {
            if (logger != null) logger.logError("Error reading motors index", e);
            // Попытка восстановить индекс
            scanAllMotors();
            return getAllMotors();
        }

        if (logger != null) logger.log("Loaded " + motors.size() + " motors from index");
        return motors;
    }

    // Получить двигатель по ID
    public ElectricMotor getMotorById(String id) {
        if (id == null) return null;
        
        File motorFolder = new File(motorsDir, id);
        File dataFile = new File(motorFolder, "data.json");
        
        if (!dataFile.exists()) {
            if (logger != null) logger.log("Motor data file not found: " + id);
            return null;
        }

        try (FileReader reader = new FileReader(dataFile)) {
            ElectricMotor motor = gson.fromJson(reader, ElectricMotor.class);
            if (motor != null && logger != null) {
                logger.log("Loaded motor: " + motor.getBrand());
            }
            return motor;
        } catch (Exception e) {
            if (logger != null) logger.logError("Error loading motor: " + id, e);
            return null;
        }
    }

    // Удалить двигатель
    public boolean deleteMotor(String id) {
        if (id == null) return false;

        File motorFolder = new File(motorsDir, id);
        if (!motorFolder.exists()) {
            if (logger != null) logger.log("Motor folder not found: " + id);
            return false;
        }

        // Удаляем все файлы в папке
        boolean deleted = deleteRecursive(motorFolder);
        
        if (deleted) {
            // Обновляем индекс
            rebuildIndex();
            if (logger != null) logger.log("Motor deleted: " + id);
        }

        return deleted;
    }

    // Добавить фото к двигателю
    public boolean addPhotoToMotor(String motorId, String photoPath) {
        ElectricMotor motor = getMotorById(motorId);
        if (motor == null) return false;

        motor.addPhotoPath(photoPath);
        return saveMotor(motor);
    }

    // Удалить фото из двигателя
    public boolean removePhotoFromMotor(String motorId, String photoPath) {
        ElectricMotor motor = getMotorById(motorId);
        if (motor == null) return false;

        motor.removePhotoPath(photoPath);
        
        // Удаляем файл фото
        File photoFile = new File(photoPath);
        if (photoFile.exists()) {
            photoFile.delete();
        }
        
        return saveMotor(motor);
    }

    // Получить папку двигателя
    public File getMotorFolder(String motorId) {
        return new File(motorsDir, motorId);
    }

    // Получить корневую папку двигателей
    public File getMotorsRootFolder() {
        return motorsDir;
    }

    // Обновить индекс
    private void updateIndex(ElectricMotor motor) {
        List<ElectricMotor> motors = getAllMotors();
        
        // Найти и обновить или добавить
        boolean found = false;
        for (int i = 0; i < motors.size(); i++) {
            if (motors.get(i).getId().equals(motor.getId())) {
                motors.set(i, motor);
                found = true;
                break;
            }
        }
        if (!found) {
            motors.add(motor);
        }

        saveIndex(motors);
    }

    // Перестроить индекс
    private void rebuildIndex() {
        scanAllMotors();
    }

    // Сохранить индекс
    private void saveIndex(List<ElectricMotor> motors) {
        File indexFile = new File(motorsDir, MOTORS_INDEX_FILE);
        try (FileWriter writer = new FileWriter(indexFile)) {
            gson.toJson(motors, writer);
            if (logger != null) logger.log("Index saved with " + motors.size() + " motors");
        } catch (IOException e) {
            if (logger != null) logger.logError("Error saving index", e);
        }
    }

    // Сканировать все папки для восстановления индекса
    private void scanAllMotors() {
        List<ElectricMotor> motors = new ArrayList<>();
        
        File[] folders = motorsDir.listFiles();
        if (folders != null) {
            for (File folder : folders) {
                if (folder.isDirectory()) {
                    File dataFile = new File(folder, "data.json");
                    if (dataFile.exists()) {
                        try (FileReader reader = new FileReader(dataFile)) {
                            ElectricMotor motor = gson.fromJson(reader, ElectricMotor.class);
                            if (motor != null) {
                                motors.add(motor);
                            }
                        } catch (Exception e) {
                            if (logger != null) logger.logError("Error scanning motor: " + folder.getName(), e);
                        }
                    }
                }
            }
        }

        saveIndex(motors);
        if (logger != null) logger.log("Scanned and indexed " + motors.size() + " motors");
    }

    // Рекурсивное удаление
    private boolean deleteRecursive(File file) {
        if (file == null || !file.exists()) return true;

        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        return file.delete();
    }

    public void close() {
        if (logger != null) {
            logger.close();
            logger = null;
        }
    }
}