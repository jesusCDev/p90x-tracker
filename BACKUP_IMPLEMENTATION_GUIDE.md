# Android Persistent Backup System Implementation Guide

This guide documents the backup system implemented in AllWorkouts that survives app uninstalls.

## Overview

The system uses a **three-layer approach**:
1. **Android Auto Backup** - Automatic cloud backup to Google Drive
2. **SAF Persistent Folder Access** - User grants permanent folder access (survives reinstall)
3. **Manual File Selection** - Fallback for edge cases

## Why This Approach?

Android's **scoped storage** (Android 10+) prevents apps from seeing files created by previous installations. This makes traditional file-based backups unreliable after uninstall/reinstall.

---

## Layer 1: Android Auto Backup

### Setup

1. **Add backup rules XML** (`res/xml/backup_rules.xml`):
```xml
<?xml version="1.0" encoding="utf-8"?>
<full-backup-content>
    <include domain="database" path="." />
    <include domain="sharedpref" path="." />
    <exclude domain="cache" path="." />
</full-backup-content>
```

2. **Update AndroidManifest.xml**:
```xml
<application
    android:allowBackup="true"
    android:fullBackupContent="@xml/backup_rules"
    ...>
```

### How It Works
- Android backs up to Google Drive when device is idle/charging/on Wi-Fi
- Restores automatically on reinstall
- Requires user to have "Backup to Google Drive" enabled in device settings
- 25MB limit per app

### Testing
```bash
# Force backup
adb shell bmgr backupnow com.your.package

# Check status
adb shell dumpsys backup | grep -A 5 "com.your.package"
```

---

## Layer 2: SAF Persistent Folder Access

This is the key feature for reliable cross-install backups.

### Concept
1. User selects a folder (e.g., `Documents/AppBackups`)
2. App requests **persistent URI permission**
3. Permission survives app uninstall
4. On reinstall, app can access the same folder

### Implementation

#### 1. Add Preference Key
```java
// PreferencesValues.java
String BACKUP_FOLDER_URI = "backup_folder_uri"; // String URI
```

#### 2. Prompt for Folder Selection
```java
private static final int PICK_BACKUP_FOLDER = 1002;

private void promptForBackupFolder() {
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION 
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    
    // Hint to start in Documents folder (Android 8+)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Uri documentsUri = Uri.parse(
            "content://com.android.externalstorage.documents/document/primary:Documents");
        intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, documentsUri);
    }
    
    startActivityForResult(intent, PICK_BACKUP_FOLDER);
}
```

#### 3. Handle Folder Selection & Persist Permission
```java
@Override
protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    if (requestCode == PICK_BACKUP_FOLDER && resultCode == RESULT_OK && data != null) {
        Uri uri = data.getData();
        if (uri != null) {
            // CRITICAL: Take persistent permission
            final int takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION 
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
            getContentResolver().takePersistableUriPermission(uri, takeFlags);
            
            // Save URI to preferences
            prefs.putString("backup_folder_uri", uri.toString());
        }
    }
}
```

#### 4. Check if Permission is Still Valid
```java
private boolean hasValidBackupFolderUri() {
    String uriString = prefs.getString("backup_folder_uri", null);
    if (uriString == null) return false;
    
    Uri uri = Uri.parse(uriString);
    for (UriPermission perm : getContentResolver().getPersistedUriPermissions()) {
        if (perm.getUri().equals(uri) && perm.isReadPermission() && perm.isWritePermission()) {
            return true;
        }
    }
    return false;
}
```

#### 5. Read Files from Folder URI
```java
private void listBackupsFromUri(Uri folderUri) {
    Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
        folderUri, DocumentsContract.getTreeDocumentId(folderUri));
    
    Cursor cursor = getContentResolver().query(
        childrenUri,
        new String[]{
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        },
        null, null, null);
    
    if (cursor != null) {
        while (cursor.moveToNext()) {
            String name = cursor.getString(0);
            String docId = cursor.getString(1);
            long modified = cursor.getLong(2);
            
            if (name.startsWith("backup_") && name.endsWith(".json")) {
                // Found a backup file
            }
        }
        cursor.close();
    }
}
```

#### 6. Read a Specific File from URI
```java
private void importBackupFromUri(Uri fileUri) {
    InputStream inputStream = getContentResolver().openInputStream(fileUri);
    // Read the file...
}

// To get file URI from folder + document ID:
Uri fileUri = DocumentsContract.buildDocumentUriUsingTree(folderUri, docId);
```

#### 7. Write to Folder URI
```java
private Uri createBackupFile(Uri folderUri, String filename) {
    Uri docUri = DocumentsContract.buildDocumentUriUsingTree(
        folderUri, DocumentsContract.getTreeDocumentId(folderUri));
    
    Uri newFileUri = DocumentsContract.createDocument(
        getContentResolver(), docUri, "application/json", filename);
    
    OutputStream out = getContentResolver().openOutputStream(newFileUri);
    // Write backup data...
    return newFileUri;
}
```

---

## Layer 3: Manual File Selection (Fallback)

For cases where SAF folder access doesn't work:

```java
private static final int PICK_BACKUP_FILE = 1001;

private void browseForBackupFile() {
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.setType("application/json");
    intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "*/*"});
    startActivityForResult(intent, PICK_BACKUP_FILE);
}
```

---

## UI Best Practices

### Import Dialog Structure
Show a list with:
1. Backups found by app (from current install)
2. "📂 Select Backup Folder..." - opens folder picker
3. "📄 Select Backup File..." - opens file picker

### List Formatting
```java
// Sort newest first
Arrays.sort(backupFiles, (f1, f2) -> Long.compare(f2.lastModified(), f1.lastModified()));

// Format with separators and emphasized date/time
String date = DateFormat.format("EEE, MMM dd yyyy", lastModified).toString();
String time = DateFormat.format("hh:mm a", lastModified).toString();
displayItems[i] = "━━━━━━━━━━━━━━━━━━━━\n" + date + "  •  " + time;
```

---

## Workflow for Fresh Install

1. User installs app (fresh or reinstall)
2. App checks if backup folder URI exists and is valid
3. **If valid**: Auto-detect backups, prompt to restore
4. **If not valid**: Prompt user to select backup folder
5. User navigates to previous backup folder
6. App lists all backups found
7. User selects one to restore

---

## Files Changed in AllWorkouts Implementation

### Core Files
- `PreferencesValues.java` - Added `BACKUP_FOLDER_URI` key
- `SettingsPrefsManager.java` - Added `getPrefSettingString()` and `update_PrefSetting(String, String)`
- `BackupManager.java` - Backup creation/import logic
- `SettingsActivity.java` - SAF folder/file picker handling
- `SettingsActivityUIManager.java` - Import dialog UI

### Manifest
- `AndroidManifest.xml` - Added `android:fullBackupContent="@xml/backup_rules"`

### Resources
- `res/xml/backup_rules.xml` - Android Auto Backup configuration

---

## Key Gotchas

1. **Permission persistence**: Must call `takePersistableUriPermission()` immediately after user selects folder
2. **URI storage**: Store as String, parse with `Uri.parse()` when needed
3. **Permission check**: Always verify permission is still valid before using
4. **Scoped storage**: Apps can only see files they created via direct file path; SAF required for cross-install access
5. **Android Auto Backup**: Requires user to have device backup enabled in system settings

---

## Testing Checklist

- [ ] Create backup, verify file appears in folder
- [ ] Import backup from list
- [ ] Uninstall app completely
- [ ] Reinstall app
- [ ] Go to Import → Select Backup Folder
- [ ] Navigate to previous backup folder
- [ ] Verify old backups are visible
- [ ] Import old backup successfully
- [ ] Verify data restored correctly
