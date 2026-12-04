package com.termux.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.os.Environment;
import android.system.Os;
import android.util.Pair;
import android.view.WindowManager;

import com.termux.R;
import com.termux.app.utils.CrashUtils;
import com.termux.shared.file.FileUtils;
import com.termux.shared.file.TermuxFileUtils;
import com.termux.shared.interact.MessageDialogUtils;
import com.termux.shared.logger.Logger;
import com.termux.shared.markdown.MarkdownUtils;
import com.termux.shared.models.ExecutionCommand;
import com.termux.shared.models.errors.Error;
import com.termux.shared.packages.PackageUtils;
import com.termux.shared.shell.TermuxShellEnvironmentClient;
import com.termux.shared.shell.TermuxTask;
import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.TermuxUtils;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static com.termux.shared.termux.TermuxConstants.TERMUX_PREFIX_DIR;
import static com.termux.shared.termux.TermuxConstants.TERMUX_PREFIX_DIR_PATH;
import static com.termux.shared.termux.TermuxConstants.TERMUX_STAGING_PREFIX_DIR;
import static com.termux.shared.termux.TermuxConstants.TERMUX_STAGING_PREFIX_DIR_PATH;

/**
 * Install the Termux bootstrap packages if necessary by following the below steps:
 * <p/>
 * (1) If $PREFIX already exist, assume that it is correct and be done. Note that this relies on that we do not create a
 * broken $PREFIX directory below.
 * <p/>
 * (2) A progress dialog is shown with "Installing..." message and a spinner.
 * <p/>
 * (3) A staging directory, $STAGING_PREFIX, is cleared if left over from broken installation below.
 * <p/>
 * (4) The zip file is loaded from a shared library.
 * <p/>
 * (5) The zip, containing entries relative to the $PREFIX, is is downloaded and extracted by a zip input stream
 * continuously encountering zip file entries:
 * <p/>
 * (5.1) If the zip entry encountered is SYMLINKS.txt, go through it and remember all symlinks to setup.
 * <p/>
 * (5.2) For every other zip entry, extract it into $STAGING_PREFIX and set execute permissions if necessary.
 */
final class TermuxInstaller {

    private static final String LOG_TAG = "TermuxInstaller";

    /** Performs bootstrap setup if necessary. */
    @SuppressWarnings("deprecation")
    static void setupBootstrapIfNeeded(final Activity activity, final Runnable whenDone) {
        String bootstrapErrorMessage;
        Error filesDirectoryAccessibleError;

        // This will also call Context.getFilesDir(), which should ensure that termux files directory
        // is created if it does not already exist
        filesDirectoryAccessibleError = TermuxFileUtils.isTermuxFilesDirectoryAccessible(activity, true, true);
        boolean isFilesDirectoryAccessible = filesDirectoryAccessibleError == null;

        // Termux can only be run as the primary user (device owner) since only that
        // account has the expected file system paths. Verify that:
        if (!PackageUtils.isCurrentUserThePrimaryUser(activity)) {
            bootstrapErrorMessage = activity.getString(R.string.bootstrap_error_not_primary_user_message, MarkdownUtils.getMarkdownCodeForString(TERMUX_PREFIX_DIR_PATH, false));
            Logger.logError(LOG_TAG, "isFilesDirectoryAccessible: " + isFilesDirectoryAccessible);
            Logger.logError(LOG_TAG, bootstrapErrorMessage);
            sendBootstrapCrashReportNotification(activity, bootstrapErrorMessage);
            MessageDialogUtils.exitAppWithErrorMessage(activity,
                activity.getString(R.string.bootstrap_error_title),
                bootstrapErrorMessage);
            return;
        }

        if (!isFilesDirectoryAccessible) {
            bootstrapErrorMessage = Error.getMinimalErrorString(filesDirectoryAccessibleError) + "\nTERMUX_FILES_DIR: " + MarkdownUtils.getMarkdownCodeForString(TermuxConstants.TERMUX_FILES_DIR_PATH, false);
            Logger.logError(LOG_TAG, bootstrapErrorMessage);
            sendBootstrapCrashReportNotification(activity, bootstrapErrorMessage);
            MessageDialogUtils.showMessage(activity,
                activity.getString(R.string.bootstrap_error_title),
                bootstrapErrorMessage, null);
            return;
        }

        // If prefix directory exists, even if its a symlink to a valid directory and symlink is not broken/dangling
        if (FileUtils.directoryFileExists(TERMUX_PREFIX_DIR_PATH, true)) {
            File[] PREFIX_FILE_LIST =  TERMUX_PREFIX_DIR.listFiles();
            // If prefix directory is empty or only contains the tmp directory
            if(PREFIX_FILE_LIST == null || PREFIX_FILE_LIST.length == 0 || (PREFIX_FILE_LIST.length == 1 && TermuxConstants.TERMUX_TMP_PREFIX_DIR_PATH.equals(PREFIX_FILE_LIST[0].getAbsolutePath()))) {
                Logger.logInfo(LOG_TAG, "The termux prefix directory \"" + TERMUX_PREFIX_DIR_PATH + "\" exists but is empty or only contains the tmp directory.");
            } else {
                if (!new File(TERMUX_PREFIX_DIR, ".ronide_bootstrap_v1").exists()) {
                    new Thread(() -> {
                        relocatePrefixScripts(TERMUX_PREFIX_DIR);
                        activity.runOnUiThread(whenDone);
                    }).start();
                } else {
                    whenDone.run();
                }
                return;
            }
        } else if (FileUtils.fileExists(TERMUX_PREFIX_DIR_PATH, false)) {
            Logger.logInfo(LOG_TAG, "The termux prefix directory \"" + TERMUX_PREFIX_DIR_PATH + "\" does not exist but another file exists at its destination.");
        }

        final ProgressDialog progress = ProgressDialog.show(activity, null, activity.getString(R.string.bootstrap_installer_body), true, false);
        new Thread() {
            @Override
            public void run() {
                try {
                    Logger.logInfo(LOG_TAG, "Installing " + TermuxConstants.TERMUX_APP_NAME + " bootstrap packages.");

                    Error error;

                    // Delete prefix staging directory or any file at its destination
                    error = FileUtils.deleteFile("termux prefix staging directory", TERMUX_STAGING_PREFIX_DIR_PATH, true);
                    if (error != null) {
                        showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                        return;
                    }

                    // Delete prefix directory or any file at its destination
                    error = FileUtils.deleteFile("termux prefix directory", TERMUX_PREFIX_DIR_PATH, true);
                    if (error != null) {
                        showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                        return;
                    }

                    // Create prefix staging directory if it does not already exist and set required permissions
                    error = TermuxFileUtils.isTermuxPrefixStagingDirectoryAccessible(true, true);
                    if (error != null) {
                        showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                        return;
                    }

                    // Create prefix directory if it does not already exist and set required permissions
                    error = TermuxFileUtils.isTermuxPrefixDirectoryAccessible(true, true);
                    if (error != null) {
                        showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                        return;
                    }

                    Logger.logInfo(LOG_TAG, "Extracting bootstrap zip to prefix staging directory \"" + TERMUX_STAGING_PREFIX_DIR_PATH + "\".");

                    final byte[] buffer = new byte[8096];
                    final List<Pair<String, String>> symlinks = new ArrayList<>(50);

                    final byte[] zipBytes = loadZipBytes();
                    try (ZipInputStream zipInput = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
                        ZipEntry zipEntry;
                        while ((zipEntry = zipInput.getNextEntry()) != null) {
                            if (zipEntry.getName().equals("SYMLINKS.txt")) {
                                BufferedReader symlinksReader = new BufferedReader(new InputStreamReader(zipInput));
                                String line;
                                while ((line = symlinksReader.readLine()) != null) {
                                    String[] parts = line.split("←");
                                    if (parts.length != 2)
                                        throw new RuntimeException("Malformed symlink line: " + line);
                                    String oldPath = parts[0];
                                    if (oldPath.startsWith("/data/data/com.termux/files")) {
                                        oldPath = TermuxConstants.TERMUX_FILES_DIR_PATH + oldPath.substring("/data/data/com.termux/files".length());
                                    }
                                    String newPath = TERMUX_STAGING_PREFIX_DIR_PATH + "/" + parts[1];
                                    symlinks.add(Pair.create(oldPath, newPath));

                                    error = ensureDirectoryExists(new File(newPath).getParentFile());
                                    if (error != null) {
                                        showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                                        return;
                                    }
                                }
                            } else {
                                String zipEntryName = zipEntry.getName();
                                File targetFile = new File(TERMUX_STAGING_PREFIX_DIR_PATH, zipEntryName);
                                boolean isDirectory = zipEntry.isDirectory();

                                error = ensureDirectoryExists(isDirectory ? targetFile : targetFile.getParentFile());
                                if (error != null) {
                                    showBootstrapErrorDialog(activity, whenDone, Error.getErrorMarkdownString(error));
                                    return;
                                }

                                if (!isDirectory) {
                                    try (FileOutputStream outStream = new FileOutputStream(targetFile)) {
                                        int readBytes;
                                        while ((readBytes = zipInput.read(buffer)) != -1)
                                            outStream.write(buffer, 0, readBytes);
                                    }
                                    if (zipEntryName.startsWith("bin/") || zipEntryName.startsWith("libexec") ||
                                        zipEntryName.startsWith("lib/apt/apt-helper") || zipEntryName.startsWith("lib/apt/methods") ||
                                        zipEntryName.equals("etc/termux/bootstrap/termux-bootstrap-second-stage.sh")) {
                                        //noinspection OctalInteger
                                        Os.chmod(targetFile.getAbsolutePath(), 0700);
                                    }
                                }
                            }
                        }
                    }

                    if (symlinks.isEmpty())
                        throw new RuntimeException("No SYMLINKS.txt encountered");
                    for (Pair<String, String> symlink : symlinks) {
                        Os.symlink(symlink.first, symlink.second);
                    }

                    Logger.logInfo(LOG_TAG, "Relocating prefix paths in extracted bootstrap scripts and configs.");
                    relocatePrefixScripts(TERMUX_STAGING_PREFIX_DIR);

                    Logger.logInfo(LOG_TAG, "Moving termux prefix staging to prefix directory.");

                    if (!TERMUX_STAGING_PREFIX_DIR.renameTo(TERMUX_PREFIX_DIR)) {
                        throw new RuntimeException("Moving termux prefix staging to prefix directory failed");
                    }

                    // Run Termux bootstrap second stage (non-fatal on relocated package prefixes).
                    String termuxBootstrapSecondStageFile = TERMUX_PREFIX_DIR_PATH + "/etc/termux/bootstrap/termux-bootstrap-second-stage.sh";
                    if (!FileUtils.fileExists(termuxBootstrapSecondStageFile, false)) {
                        Logger.logInfo(LOG_TAG, "Not running Termux bootstrap second stage since script not found at \"" + termuxBootstrapSecondStageFile + "\" path.");
                    } else if (FileUtils.fileExists(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH + "/bash", true)) {
                        Logger.logInfo(LOG_TAG, "Running Termux bootstrap second stage.");
                        try {
                            ExecutionCommand executionCommand = new ExecutionCommand(-1,
                                termuxBootstrapSecondStageFile, null, null,
                                null, true, false);
                            executionCommand.commandLabel = "Termux Bootstrap Second Stage Command";
                            executionCommand.backgroundCustomLogLevel = Logger.LOG_LEVEL_NORMAL;
                            TermuxTask termuxTask = TermuxTask.execute(activity, executionCommand, null, new TermuxShellEnvironmentClient(), true);
                            if (termuxTask == null || !executionCommand.isSuccessful() || executionCommand.resultData.exitCode != 0) {
                                Logger.logWarn(LOG_TAG, "Termux bootstrap second stage returned non-zero; continuing with relocated prefix.");
                            }
                        } catch (Exception secondStageEx) {
                            Logger.logWarn(LOG_TAG, "Termux bootstrap second stage skipped: " + secondStageEx.getMessage());
                        }
                    }

                    Logger.logInfo(LOG_TAG, "Bootstrap packages installed successfully.");
                    activity.runOnUiThread(whenDone);

                } catch (final Exception e) {
                    showBootstrapErrorDialog(activity, whenDone, Logger.getStackTracesMarkdownString(null, Logger.getStackTracesStringArray(e)));

                } finally {
                    activity.runOnUiThread(() -> {
                        try {
                            progress.dismiss();
                        } catch (RuntimeException e) {
                            // Activity already dismissed - ignore.
                        }
                    });
                }
            }
        }.start();
    }

    public static void showBootstrapErrorDialog(Activity activity, Runnable whenDone, String message) {
        Logger.logErrorExtended(LOG_TAG, "Bootstrap Error:\n" + message);

        // Send a notification with the exception so that the user knows why bootstrap setup failed
        sendBootstrapCrashReportNotification(activity, message);

        activity.runOnUiThread(() -> {
            try {
                new AlertDialog.Builder(activity).setTitle(R.string.bootstrap_error_title).setMessage(R.string.bootstrap_error_body)
                    .setNegativeButton(R.string.bootstrap_error_abort, (dialog, which) -> {
                        dialog.dismiss();
                        activity.finish();
                    })
                    .setPositiveButton(R.string.bootstrap_error_try_again, (dialog, which) -> {
                        dialog.dismiss();
                        FileUtils.deleteFile("termux prefix directory", TERMUX_PREFIX_DIR_PATH, true);
                        TermuxInstaller.setupBootstrapIfNeeded(activity, whenDone);
                    }).show();
            } catch (WindowManager.BadTokenException e1) {
                // Activity already dismissed - ignore.
            }
        });
    }

    private static void sendBootstrapCrashReportNotification(Activity activity, String message) {
        CrashUtils.sendCrashReportNotification(activity, LOG_TAG,
            "## Bootstrap Error\n\n" + message + "\n\n" +
                TermuxUtils.getTermuxDebugMarkdownString(activity),
            true, true);
    }

    static void setupStorageSymlinks(final Context context) {
        final String LOG_TAG = "termux-storage";

        Logger.logInfo(LOG_TAG, "Setting up storage symlinks.");

        new Thread() {
            public void run() {
                try {
                    Error error;
                    File storageDir = TermuxConstants.TERMUX_STORAGE_HOME_DIR;

                    error = FileUtils.clearDirectory("~/storage", storageDir.getAbsolutePath());
                    if (error != null) {
                        Logger.logErrorAndShowToast(context, LOG_TAG, error.getMessage());
                        Logger.logErrorExtended(LOG_TAG, "Setup Storage Error\n" + error.toString());
                        CrashUtils.sendCrashReportNotification(context, LOG_TAG, "## Setup Storage Error\n\n" + Error.getErrorMarkdownString(error), true, true);
                        return;
                    }

                    Logger.logInfo(LOG_TAG, "Setting up storage symlinks at ~/storage/shared, ~/storage/downloads, ~/storage/dcim, ~/storage/pictures, ~/storage/music and ~/storage/movies for directories in \"" + Environment.getExternalStorageDirectory().getAbsolutePath() + "\".");

                    File sharedDir = Environment.getExternalStorageDirectory();
                    Os.symlink(sharedDir.getAbsolutePath(), new File(storageDir, "shared").getAbsolutePath());

                    File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    Os.symlink(downloadsDir.getAbsolutePath(), new File(storageDir, "downloads").getAbsolutePath());

                    File dcimDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM);
                    Os.symlink(dcimDir.getAbsolutePath(), new File(storageDir, "dcim").getAbsolutePath());

                    File picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
                    Os.symlink(picturesDir.getAbsolutePath(), new File(storageDir, "pictures").getAbsolutePath());

                    File musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC);
                    Os.symlink(musicDir.getAbsolutePath(), new File(storageDir, "music").getAbsolutePath());

                    File moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES);
                    Os.symlink(moviesDir.getAbsolutePath(), new File(storageDir, "movies").getAbsolutePath());

                    final File[] dirs = context.getExternalFilesDirs(null);
                    if (dirs != null && dirs.length > 1) {
                        for (int i = 1; i < dirs.length; i++) {
                            File dir = dirs[i];
                            if (dir == null) continue;
                            String symlinkName = "external-" + i;
                            Logger.logInfo(LOG_TAG, "Setting up storage symlinks at ~/storage/" + symlinkName + " for \"" + dir.getAbsolutePath() + "\".");
                            Os.symlink(dir.getAbsolutePath(), new File(storageDir, symlinkName).getAbsolutePath());
                        }
                    }

                    Logger.logInfo(LOG_TAG, "Storage symlinks created successfully.");
                } catch (Exception e) {
                    Logger.logErrorAndShowToast(context, LOG_TAG, e.getMessage());
                    Logger.logStackTraceWithMessage(LOG_TAG, "Setup Storage Error: Error setting up link", e);
                    CrashUtils.sendCrashReportNotification(context, LOG_TAG, "## Setup Storage Error\n\n" + Logger.getStackTracesMarkdownString(null, Logger.getStackTracesStringArray(e)), true, true);
                }
            }
        }.start();
    }

    private static Error ensureDirectoryExists(File directory) {
        return FileUtils.createDirectoryFile(directory.getAbsolutePath());
    }

    public static void relocatePrefixScripts(File prefixDir) {
        if (prefixDir == null || !prefixDir.isDirectory()) return;
        final String oldFilesPath = "/data/data/com.termux/files";
        final String newFilesPath = TermuxConstants.TERMUX_FILES_DIR_PATH;
        final String newPrefixPath = TermuxConstants.TERMUX_PREFIX_DIR_PATH;

        // Ensure tmp dir exists inside prefix
        new File(prefixDir, "tmp").mkdirs();

        if (!oldFilesPath.equals(newFilesPath)) {
            String[] subDirs = new String[]{"bin", "etc", "libexec", "lib/apt", "share/termux", "var/lib/dpkg"};
            for (String sub : subDirs) {
                File dir = new File(prefixDir, sub);
                if (dir.isDirectory()) {
                    relocateTextFilesRecursive(dir, oldFilesPath, newFilesPath);
                }
            }
        }

        ensureOfficialAptConfig(prefixDir);

        // Write marker indicating prefix scripts have been relocated
        try {
            File marker = new File(prefixDir, ".ronide_bootstrap_v1");
            try (FileOutputStream fos = new FileOutputStream(marker)) {
                fos.write("ok\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            Logger.logWarn(LOG_TAG, "Failed writing bootstrap marker: " + e.getMessage());
        }
    }

    /**
     * Ensures official Termux APT, dpkg, repo sources (main + x11-repo + tur-repo),
     * and clean environment variables are configured for the app's prefix without
     * modifying or wrapping any official Termux commands.
     */
    public static void ensureOfficialAptConfig(File prefixDir) {
        if (prefixDir == null || !prefixDir.isDirectory()) return;
        final String newFilesPath = TermuxConstants.TERMUX_FILES_DIR_PATH;
        final String newPrefixPath = TermuxConstants.TERMUX_PREFIX_DIR_PATH;

        // Create dpkg instdir symlink so official dpkg unpacks official Termux .debs
        // (archived under ./data/data/com.termux/files/usr/...) directly into $PREFIX
        File dpkgRootDir = new File(newFilesPath, "dpkg-root");
        try {
            File mappedFilesDir = new File(dpkgRootDir, "data/data/com.termux/files");
            mappedFilesDir.mkdirs();
            File mappedUsr = new File(mappedFilesDir, "usr");
            try {
                Os.lstat(mappedUsr.getAbsolutePath());
            } catch (Exception missing) {
                Os.symlink(newPrefixPath, mappedUsr.getAbsolutePath());
            }
        } catch (Exception e) {
            Logger.logWarn(LOG_TAG, "Failed creating dpkg instdir symlink: " + e.getMessage());
        }

        // Write complete official APT configuration pointing all Dir:: and DPkg:: paths to $PREFIX
        try {
            File aptConfDir = new File(prefixDir, "etc/apt/apt.conf.d");
            aptConfDir.mkdirs();
            File ronConf = new File(aptConfDir, "99-ronide.conf");
            StringBuilder conf = new StringBuilder();
            conf.append("Dir \"").append(newPrefixPath).append("/\";\n");
            conf.append("Dir::State \"").append(newPrefixPath).append("/var/lib/apt\";\n");
            conf.append("Dir::State::lists \"").append(newPrefixPath).append("/var/lib/apt/lists\";\n");
            conf.append("Dir::State::status \"").append(newPrefixPath).append("/var/lib/dpkg/status\";\n");
            conf.append("Dir::Cache \"").append(newPrefixPath).append("/var/cache/apt\";\n");
            conf.append("Dir::Cache::archives \"").append(newPrefixPath).append("/var/cache/apt/archives\";\n");
            conf.append("Dir::Etc \"").append(newPrefixPath).append("/etc/apt\";\n");
            conf.append("Dir::Etc::sourcelist \"").append(newPrefixPath).append("/etc/apt/sources.list\";\n");
            conf.append("Dir::Etc::sourceparts \"").append(newPrefixPath).append("/etc/apt/sources.list.d\";\n");
            conf.append("Dir::Etc::main \"").append(newPrefixPath).append("/etc/apt/apt.conf\";\n");
            conf.append("Dir::Etc::parts \"").append(newPrefixPath).append("/etc/apt/apt.conf.d\";\n");
            conf.append("Dir::Etc::preferences \"").append(newPrefixPath).append("/etc/apt/preferences\";\n");
            conf.append("Dir::Etc::preferencesparts \"").append(newPrefixPath).append("/etc/apt/preferences.d\";\n");
            conf.append("Dir::Etc::trusted \"").append(newPrefixPath).append("/etc/apt/trusted.gpg\";\n");
            conf.append("Dir::Etc::trustedparts \"").append(newPrefixPath).append("/etc/apt/trusted.gpg.d\";\n");
            conf.append("Dir::Log \"").append(newPrefixPath).append("/var/log/apt\";\n");
            conf.append("Dir::Bin::methods \"").append(newPrefixPath).append("/lib/apt/methods\";\n");
            conf.append("Dir::Bin::solvers:: \"").append(newPrefixPath).append("/lib/apt/solvers\";\n");
            conf.append("Dir::Bin::planners:: \"").append(newPrefixPath).append("/lib/apt/planners\";\n");
            conf.append("Dir::Bin::dpkg \"").append(newPrefixPath).append("/bin/dpkg\";\n");
            conf.append("Dir::Bin::gpg \"").append(newPrefixPath).append("/bin/gpgv\";\n");
            if (!"/data/data/com.termux/files".equals(newFilesPath)) {
                conf.append("DPkg::Options {\n");
                conf.append("  \"--admindir=").append(newPrefixPath).append("/var/lib/dpkg\";\n");
                conf.append("  \"--instdir=").append(dpkgRootDir.getAbsolutePath()).append("\";\n");
                conf.append("  \"--force-script-chrootless\";\n");
                conf.append("};\n");
            } else {
                conf.append("DPkg::Options {\"--admindir=").append(newPrefixPath).append("/var/lib/dpkg\";};\n");
            }
            try (FileOutputStream fos = new FileOutputStream(ronConf)) {
                fos.write(conf.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            Logger.logWarn(LOG_TAG, "Failed writing 99-ronide.conf: " + e.getMessage());
        }

        // Pre-install official x11-repo and tur-repo APT sources
        try {
            File sourcesD = new File(prefixDir, "etc/apt/sources.list.d");
            sourcesD.mkdirs();
            File x11List = new File(sourcesD, "x11.list");
            if (!x11List.exists()) {
                try (FileOutputStream fos = new FileOutputStream(x11List)) {
                    fos.write("deb https://packages-cf.termux.dev/apt/termux-x11 x11 main\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
            }
            File turList = new File(sourcesD, "tur.list");
            String turLine = "deb [trusted=yes] https://tur.kcubeterm.com tur-packages tur tur-on-device tur-nightly\n";
            boolean needsTurWrite = !turList.exists();
            if (!needsTurWrite && turList.length() < 4096) {
                byte[] existingBytes = new byte[(int) turList.length()];
                try (java.io.FileInputStream fis = new java.io.FileInputStream(turList)) {
                    int n = fis.read(existingBytes);
                    String existing = n > 0 ? new String(existingBytes, 0, n, java.nio.charset.StandardCharsets.UTF_8) : "";
                    if (!existing.contains("[trusted=yes]")) {
                        needsTurWrite = true;
                    }
                }
            }
            if (needsTurWrite) {
                try (FileOutputStream fos = new FileOutputStream(turList)) {
                    fos.write(turLine.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
            }
        } catch (Exception e) {
            Logger.logWarn(LOG_TAG, "Failed writing pre-installed repo lists: " + e.getMessage());
        }

        // Pure environment variables only — zero shell functions, zero command overrides, zero prompt overrides
        try {
            File profileD = new File(prefixDir, "etc/profile.d");
            profileD.mkdirs();
            File envScript = new File(profileD, "ronide-env.sh");
            String scriptContent =
                "export PREFIX=\"" + newPrefixPath + "\"\n" +
                "export SHELL=\"" + newPrefixPath + "/bin/bash\"\n" +
                "export TERMINFO=\"" + newPrefixPath + "/share/terminfo\"\n" +
                "export TERMINFO_DIRS=\"" + newPrefixPath + "/share/terminfo\"\n" +
                "export LD_LIBRARY_PATH=\"" + newPrefixPath + "/lib\"\n" +
                "export SSL_CERT_FILE=\"" + newPrefixPath + "/etc/tls/cert.pem\"\n" +
                "export SSL_CERT_DIR=\"" + newPrefixPath + "/etc/tls/certs\"\n" +
                "export CURL_CA_BUNDLE=\"" + newPrefixPath + "/etc/tls/cert.pem\"\n" +
                "export GIT_SSL_CAINFO=\"" + newPrefixPath + "/etc/tls/cert.pem\"\n" +
                "export INPUTRC=\"" + newPrefixPath + "/etc/inputrc\"\n" +
                "export APT_CONFIG=\"" + newPrefixPath + "/etc/apt/apt.conf.d/99-ronide.conf\"\n" +
                "export DPKG_ADMINDIR=\"" + newPrefixPath + "/var/lib/dpkg\"\n" +
                "export DISPLAY=\"${DISPLAY:-127.0.0.1:0}\"\n" +
                "export GDK_BACKEND=\"x11\"\n" +
                "export QT_QPA_PLATFORM=\"xcb\"\n" +
                "export SDL_VIDEODRIVER=\"x11\"\n";
            try (FileOutputStream fos = new FileOutputStream(envScript)) {
                fos.write(scriptContent.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            Logger.logWarn(LOG_TAG, "Failed writing ronide-env.sh: " + e.getMessage());
        }
    }

    private static void relocateTextFilesRecursive(File dir, String oldPath, String newPath) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            try {
                android.system.StructStat st = Os.lstat(child.getAbsolutePath());
                if (android.system.OsConstants.S_ISLNK(st.st_mode)) {
                    continue;
                }
                if (android.system.OsConstants.S_ISDIR(st.st_mode)) {
                    relocateTextFilesRecursive(child, oldPath, newPath);
                    continue;
                }
                if (!android.system.OsConstants.S_ISREG(st.st_mode)) {
                    continue;
                }
                long len = child.length();
                if (len <= 0 || len > 2 * 1024 * 1024) continue;

                byte[] data = new byte[(int) len];
                try (java.io.FileInputStream fis = new java.io.FileInputStream(child)) {
                    int off = 0;
                    while (off < data.length) {
                        int r = fis.read(data, off, data.length - off);
                        if (r <= 0) break;
                        off += r;
                    }
                }
                // Skip ELF binaries
                if (data.length >= 4 && data[0] == 0x7F && data[1] == 'E' && data[2] == 'L' && data[3] == 'F') {
                    continue;
                }
                // Skip binary files containing NUL bytes in first 512 bytes
                int checkLen = Math.min(data.length, 512);
                boolean isBinary = false;
                for (int i = 0; i < checkLen; i++) {
                    if (data[i] == 0) {
                        isBinary = true;
                        break;
                    }
                }
                if (isBinary) continue;

                String text = new String(data, java.nio.charset.StandardCharsets.UTF_8);
                if (!text.contains(oldPath)) continue;

                String patched = text.replace(oldPath, newPath);
                int prevMode = st.st_mode & 0777;
                try (FileOutputStream fos = new FileOutputStream(child)) {
                    fos.write(patched.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                if (prevMode != 0) {
                    Os.chmod(child.getAbsolutePath(), prevMode);
                }
            } catch (Exception ignored) {
                // Skip unreadable/special entries
            }
        }
    }

    public static byte[] loadZipBytes() {
        // Only load the shared library when necessary to save memory usage.
        System.loadLibrary("termux-bootstrap");
        return getZip();
    }

    public static native byte[] getZip();

}
