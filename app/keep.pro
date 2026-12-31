# Made by name at run time: the widgets run on Glance, which works through WorkManager and its database.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
-keep class * extends androidx.work.InputMerger { <init>(); }
-keep class * implements androidx.startup.Initializer { <init>(); }
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
