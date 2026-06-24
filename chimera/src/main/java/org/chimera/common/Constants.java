package org.chimera.common;

/**
 * Trimmed copy of the GMS {@code Constants} class for the
 * standalone gms-MLkit project. The original referenced a generated
 * {@code com.google.android.gms.common.BuildConfig}; here GMS_VERSION_CODE is a
 * literal so the class has no build-time dependency. Only {@link #GMS_PACKAGE_NAME}
 * is actually consumed by the Chimera kernel (used to strip the container prefix
 * from component class names).
 */
public class Constants {
    public static final int GMS_VERSION_CODE = 261133000;
    public static final String GMS_PACKAGE_NAME = "com.google.android.gms";
    public static final String GSF_PACKAGE_NAME = "com.google.android.gsf";
    public static final String GMS_PACKAGE_SIGNATURE_SHA1 = "38918a453d07199354f8b19af05ec6562ced5788";
    public static final String GMS_SECONDARY_PACKAGE_SIGNATURE_SHA1 = "bd32424203e0fb25f36b57e5aa356f9bdd1da998";
    @Deprecated
    public static final int MAX_REFERENCE_VERSION = GMS_VERSION_CODE;
    public static final String VENDING_PACKAGE_NAME = "com.android.vending";
}
