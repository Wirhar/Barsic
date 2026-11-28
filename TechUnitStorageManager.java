package com.my.rnbarsic;

import android.content.Context;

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

public class TechUnitStorageManager {
    private static final String TAG = "TechUnitStorageManager";
    private static final String TECH_UNITS_FOLDER = "tech_units";
    private static final String TECH_UNITS_INDEX_FILE = "tech_units_index.json";

    private final Context context;
    private final File techUnitsDir;
    private final Gson gson;
    private ParserLogger logger;

    public TechUnitStorageManager(Context context) {
        this.context = context.getApplicationContext();
        this.techUnitsDir = new File(context.getFilesDir(), TECH_UNITS_FOLDER);
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        
        try {
            this.logger = new ParserLogger(context, TAG);
            this.logger.log("TechUnitStorageManager initialized");
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (!techUnitsDir.exists()) {
            techUnitsDir.mkdirs();
            if (logger != null) logger.log("Created tech units directory: " + techUnitsDir.getAbsolutePath());
        }
    }

    public boolean saveTechUnit(TechUnit unit) {
        if (unit == null || unit.getId() == null) {
            if (logger != null) logger.log("Invalid tech unit data");
            return false;
        }

        try {
            File unitFolder = new File(techUnitsDir, unit.getId());
            if (!unitFolder.exists()) {
                unitFolder.mkdirs();
            }

            File dataFile = new File(unitFolder, "data.json");
            try (FileWriter writer = new FileWriter(dataFile)) {
                gson.toJson(unit, writer);
            }

            updateIndex(unit);
            
            if (logger != null) logger.log("Tech unit saved: " + unit.getName() + " (ID: " + unit.getId() + ")");
            return true;
        } catch (IOException e) {
            if (logger != null) logger.logError("Error saving tech unit", e);
            return false;
        }
    }

    public List<TechUnit> getAllTechUnits() {
        List<TechUnit> units = new ArrayList<>();
        File indexFile = new File(techUnitsDir, TECH_UNITS_INDEX_FILE);

        if (!indexFile.exists()) {
            scanAllUnits();
            return getAllTechUnits();
        }

        try (FileReader reader = new FileReader(indexFile)) {
            Type listType = new TypeToken<List<TechUnit>>() {}.getType();
            List<TechUnit> loaded = gson.fromJson(reader, listType);
            if (loaded != null) {
                units.addAll(loaded);
            }
        } catch (Exception e) {
            if (logger != null) logger.logError("Error reading tech units index", e);
            scanAllUnits();
            return getAllTechUnits();
        }

        if (logger != null) logger.log("Loaded " + units.size() + " tech units from index");
        return units;
    }

    public TechUnit getTechUnitById(String id) {
        if (id == null) return null;
        
        File unitFolder = new File(techUnitsDir, id);
        File dataFile = new File(unitFolder, "data.json");
        
        if (!dataFile.exists()) {
            if (logger != null) logger.log("Tech unit data file not found: " + id);
            return null;
        }

        try (FileReader reader = new FileReader(dataFile)) {
            TechUnit unit = gson.fromJson(reader, TechUnit.class);
            if (unit != null && logger != null) {
                logger.log("Loaded tech unit: " + unit.getName());
            }
            return unit;
        } catch (Exception e) {
            if (logger != null) logger.logError("Error loading tech unit: " + id, e);
            return null;
        }
    }

    public boolean deleteTechUnit(String id) {
        if (id == null) return false;

        File unitFolder = new File(techUnitsDir, id);
        if (!unitFolder.exists()) {
            if (logger != null) logger.log("Tech unit folder not found: " + id);
            return false;
        }

        boolean deleted = deleteRecursive(unitFolder);
        
        if (deleted) {
            rebuildIndex();
            if (logger != null) logger.log("Tech unit deleted: " + id);
        }

        return deleted;
    }

    public File getTechUnitFolder(String id) {
        return new File(techUnitsDir, id);
    }

    public File getTechUnitsRootFolder() {
        return techUnitsDir;
    }

    private void updateIndex(TechUnit unit) {
        List<TechUnit> units = getAllTechUnits();
        
        boolean found = false;
        for (int i = 0; i < units.size(); i++) {
            if (units.get(i).getId().equals(unit.getId())) {
                units.set(i, unit);
                found = true;
                break;
            }
        }
        if (!found) {
            units.add(unit);
        }

        saveIndex(units);
    }

    private void rebuildIndex() {
        scanAllUnits();
    }

    private void saveIndex(List<TechUnit> units) {
        File indexFile = new File(techUnitsDir, TECH_UNITS_INDEX_FILE);
        try (FileWriter writer = new FileWriter(indexFile)) {
            gson.toJson(units, writer);
            if (logger != null) logger.log("Index saved with " + units.size() + " tech units");
        } catch (IOException e) {
            if (logger != null) logger.logError("Error saving index", e);
        }
    }

    private void scanAllUnits() {
        List<TechUnit> units = new ArrayList<>();
        
        File[] folders = techUnitsDir.listFiles();
        if (folders != null) {
            for (File folder : folders) {
                if (folder.isDirectory()) {
                    File dataFile = new File(folder, "data.json");
                    if (dataFile.exists()) {
                        try (FileReader reader = new FileReader(dataFile)) {
                            TechUnit unit = gson.fromJson(reader, TechUnit.class);
                            if (unit != null) {
                                units.add(unit);
                            }
                        } catch (Exception e) {
                            if (logger != null) logger.logError("Error scanning tech unit: " + folder.getName(), e);
                        }
                    }
                }
            }
        }

        saveIndex(units);
        if (logger != null) logger.log("Scanned and indexed " + units.size() + " tech units");
    }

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