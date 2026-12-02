# Kuromoji loads its dictionary by class package: its classes must keep their names.
-keep class com.atilika.kuromoji.** { *; }

# Readable stack traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
