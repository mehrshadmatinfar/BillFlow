# The file format uses these field names for plain and password-protected backups.
-keepattributes Signature
-keep class com.billflow.app.Book { *; }
-keep class com.billflow.app.Person { *; }
-keep class com.billflow.app.Plan { *; }
-keep class com.billflow.app.Payment { *; }
-keep class com.billflow.app.Jalali { *; }
-keep enum com.billflow.app.Kind { *; }
