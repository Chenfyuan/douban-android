-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-dontwarn org.jspecify.**
-dontwarn okhttp3.internal.**
-dontwarn com.google.re2j.**
-keep public class org.jsoup.** { public *; }
-dontwarn com.kyant.**
-assumenosideeffects class android.util.Log { public static int v(...); public static int d(...); public static int i(...); }

# 0.3.1：WorkManager 用反射实例化 Room 生成的 *_Impl（无参构造），R8 删掉构造会导致进程启动即崩
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { <init>(); }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { <init>(); }
