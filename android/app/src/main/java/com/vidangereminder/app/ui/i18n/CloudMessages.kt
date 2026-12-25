package com.vidangereminder.app.ui.i18n

import com.vidangereminder.app.model.AppLanguage

fun cloudMessage(message: String, language: AppLanguage, error: Boolean = false): String {
    if (language == AppLanguage.EN) return message
    fun t(fr: String, ar: String) = if (language == AppLanguage.FR) fr else ar
    if (error) return t("La synchronisation a échoué. Vérifiez la connexion et réessayez.",
        "فشلت المزامنة. تحقق من الاتصال وحاول مجددًا.")
    return when {
        message.startsWith("Check your email") -> t("Vérifiez votre e-mail pour confirmer votre compte.", "تحقق من بريدك لتأكيد الحساب.")
        message.startsWith("If the address") -> t("Un e-mail de réinitialisation a été envoyé si le compte existe.", "إذا كان الحساب موجودًا فسيصلك بريد لإعادة التعيين.")
        message.startsWith("Signed out") -> t("Déconnexion effectuée.", "تم تسجيل الخروج.")
        message.startsWith("Account deleted online") -> t("Compte supprimé en ligne. Effacez les données de l’application pour retirer les copies locales restantes.", "تم حذف الحساب عبر الإنترنت. امسح بيانات التطبيق لإزالة النسخ المحلية المتبقية.")
        message.startsWith("Account deleted") -> t("Compte supprimé.", "تم حذف الحساب.")
        message.startsWith("Password updated") -> t("Mot de passe modifié.", "تم تحديث كلمة المرور.")
        message.contains("conflict", ignoreCase = true) -> t("Des conflits nécessitent votre attention.", "توجد تعارضات تحتاج إلى مراجعة.")
        message.startsWith("Cloud data loaded") -> t("Données cloud chargées.", "تم تحميل البيانات السحابية.")
        message.startsWith("Local and cloud") -> t("Données fusionnées.", "تم دمج البيانات.")
        message.startsWith("Conflict choice") -> t("Choix enregistré.", "تم حفظ الاختيار.")
        else -> t("Synchronisation terminée.", "اكتملت المزامنة.")
    }
}
