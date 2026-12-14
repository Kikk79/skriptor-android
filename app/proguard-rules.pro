# OkHttp: optionale Plattform-Integrationen, die auf Android nicht existieren.
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# Tink (ueber androidx.security-crypto) referenziert Errorprone-Annotationen,
# die nur zur Compile-Zeit existieren.
-dontwarn com.google.errorprone.annotations.**
