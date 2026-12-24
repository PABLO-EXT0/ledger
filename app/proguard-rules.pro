# R8 keeps manifest components (activities, services, receivers, widget, tile) and Room's generated
# classes automatically. Nothing else here is accessed by reflection. If a release-only crash ever appears,
# add the missing class with -keep and rebuild.

# The start screens call these by name from their page.
-keepclassmembers class com.daygroups.app.ui.jelly.JellyHost$Bridge {
    @android.webkit.JavascriptInterface <methods>;
}
