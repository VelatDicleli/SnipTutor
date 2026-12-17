package com.kalemleciz.overlay;

import android.view.View;

import androidx.lifecycle.ViewTreeLifecycleOwner;
import androidx.lifecycle.ViewTreeViewModelStoreOwner;
import androidx.savedstate.ViewTreeSavedStateRegistryOwner;

/**
 * Attaches the owner trio to the ComposeView tree inside WindowManager.
 * Written in Java: these ViewTree* classes are marked internal in Kotlin
 * metadata, so the Kotlin compiler refuses direct access; they are public
 * at the bytecode level, so access via Java works fine.
 */
public final class OverlayViewTreeAttacher {

    private OverlayViewTreeAttacher() {}

    public static void attach(View view, OverlayLifecycleOwner owner) {
        ViewTreeLifecycleOwner.set(view, owner);
        ViewTreeSavedStateRegistryOwner.set(view, owner);
        ViewTreeViewModelStoreOwner.set(view, owner);
    }
}
