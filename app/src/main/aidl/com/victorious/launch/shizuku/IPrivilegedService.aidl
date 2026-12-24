package com.victorious.launch.shizuku;

interface IPrivilegedService {
    String freeze(String packageName, boolean frozen, int userId);
    String hide(String packageName, boolean hidden, int userId);
    String forceStop(String packageName, int userId);
    String grantUsageAccess(String packageName);
    String createManagedProfile(String name);
    String quietMode(int userId, boolean quiet);
    String installExisting(String packageName, int userId);
    String grantWriteSecureSettings(String packageName);
    String listAdbModules();
    String packagePath(String packageName);
    String installRootModule(String kind, String zipPath);
    String setAllowedNetworkTypes(long bitmask);
    String setAllowed2g(boolean allowed);
    String setPreferredNetworkMode(int mode);
    String radioRecover();
    /** Generic argv exec for user-initiated dev tools. Never reachable from the bridge. */
    String exec(in String[] argv);
    /**
     * Streams a verified fleet APK into `pm install -r` as the Shizuku user, with
     * [installerPackage] as installer of record. The app checks checksum, signer and package
     * name before it calls this; only the fleet update job does.
     */
    String installApk(in ParcelFileDescriptor apk, long sizeBytes, String installerPackage);
    void destroy();
}
