# Generates app/src/main/res/values*/strings.xml from one table.
import os
KEYS = ["new_chat","chats","settings","delete","rename","cancel","save","copy","copied","stop","send","message_hint",
"empty_title","empty_hint","no_key","open_settings","system_prompt","system_prompt_hint","model","provider","choose_model",
"fetch_models","search_or_type","no_models","loading","error","appearance","theme_system","theme_light","theme_dark",
"dynamic_color","language","language_system","api_keys","api_key","base_url","chat_defaults","temperature",
"default_system_prompt","about","version","keys_note","rename_chat","title","delete_chat_q","back","menu","you","assistant","use_model","theme","about_text"]
T = {
"en": ["New chat","Chats","Settings","Delete","Rename","Cancel","Save","Copy","Copied","Stop","Send","Message",
"How can I help you today?","Pick a provider and model, then start chatting.","No API key set for %1$s. Add it in Settings.","Open Settings","System prompt","Optional instructions for the assistant","Model","Provider","Choose model",
"Fetch models","Search or type a model ID","No models loaded. Type a model ID manually or fetch the list.","Loading…","Error","Appearance","System","Light","Dark",
"Dynamic color (Android 12+)","Language","System default","API keys","API key","Base URL","Chat defaults","Temperature: %1$s",
"Default system prompt","About","Version %1$s","Keys are stored encrypted on this device and sent only to the provider you use.","Rename chat","Title","Delete this chat?","Back","Menu","You","Assistant","Use this model","Theme","eveAI runs AI models with your own API keys."],
"bn": ["নতুন চ্যাট","চ্যাটসমূহ","সেটিংস","মুছুন","নাম পরিবর্তন","বাতিল","সংরক্ষণ","কপি","কপি হয়েছে","থামান","পাঠান","বার্তা",
"আজ আমি কীভাবে সাহায্য করতে পারি?","একটি প্রোভাইডার ও মডেল বেছে নিয়ে চ্যাট শুরু করুন।","%1$s-এর জন্য কোনো API কী নেই। সেটিংসে যোগ করুন।","সেটিংস খুলুন","সিস্টেম প্রম্পট","সহকারীর জন্য ঐচ্ছিক নির্দেশনা","মডেল","প্রোভাইডার","মডেল বাছুন",
"মডেল আনুন","খুঁজুন বা মডেল আইডি লিখুন","কোনো মডেল লোড হয়নি। আইডি নিজে লিখুন বা তালিকা আনুন।","লোড হচ্ছে…","ত্রুটি","চেহারা","সিস্টেম","লাইট","ডার্ক",
"ডাইনামিক রং (Android 12+)","ভাষা","সিস্টেম ডিফল্ট","API কী","API কী","বেস URL","চ্যাট ডিফল্ট","তাপমাত্রা: %1$s",
"ডিফল্ট সিস্টেম প্রম্পট","সম্পর্কে","সংস্করণ %1$s","কী এই ডিভাইসে এনক্রিপ্ট করে রাখা হয় এবং শুধু আপনার ব্যবহৃত প্রোভাইডারে পাঠানো হয়।","চ্যাটের নাম বদলান","শিরোনাম","এই চ্যাট মুছবেন?","ফিরে যান","মেনু","আপনি","সহকারী","এই মডেল ব্যবহার করুন","থিম","eveAI আপনার নিজের API কী দিয়ে AI মডেল চালায়।"],
"hi": ["नई चैट","चैट","सेटिंग्स","हटाएँ","नाम बदलें","रद्द करें","सहेजें","कॉपी","कॉपी हो गया","रोकें","भेजें","संदेश",
"आज मैं आपकी कैसे मदद कर सकता हूँ?","एक प्रदाता और मॉडल चुनें, फिर चैट शुरू करें।","%1$s के लिए कोई API कुंजी नहीं है। सेटिंग्स में जोड़ें।","सेटिंग्स खोलें","सिस्टम प्रॉम्प्ट","सहायक के लिए वैकल्पिक निर्देश","मॉडल","प्रदाता","मॉडल चुनें",
"मॉडल लाएँ","खोजें या मॉडल ID लिखें","कोई मॉडल लोड नहीं हुआ। ID खुद लिखें या सूची लाएँ।","लोड हो रहा है…","त्रुटि","रूप","सिस्टम","लाइट","डार्क",
"डायनामिक रंग (Android 12+)","भाषा","सिस्टम डिफ़ॉल्ट","API कुंजियाँ","API कुंजी","बेस URL","चैट डिफ़ॉल्ट","तापमान: %1$s",
"डिफ़ॉल्ट सिस्टम प्रॉम्प्ट","परिचय","संस्करण %1$s","कुंजियाँ इस डिवाइस पर एन्क्रिप्ट करके रखी जाती हैं और केवल आपके चुने प्रदाता को भेजी जाती हैं।","चैट का नाम बदलें","शीर्षक","यह चैट हटाएँ?","वापस","मेनू","आप","सहायक","यह मॉडल इस्तेमाल करें","थीम","eveAI आपकी अपनी API कुंजियों से AI मॉडल चलाता है।"],
"ar": ["محادثة جديدة","المحادثات","الإعدادات","حذف","إعادة تسمية","إلغاء","حفظ","نسخ","تم النسخ","إيقاف","إرسال","رسالة",
"كيف يمكنني مساعدتك اليوم؟","اختر مزوّدًا ونموذجًا ثم ابدأ المحادثة.","لا يوجد مفتاح API لـ %1$s. أضفه في الإعدادات.","فتح الإعدادات","موجّه النظام","تعليمات اختيارية للمساعد","النموذج","المزوّد","اختيار النموذج",
"جلب النماذج","ابحث أو اكتب معرّف النموذج","لم يتم تحميل نماذج. اكتب المعرّف يدويًا أو اجلب القائمة.","جارٍ التحميل…","خطأ","المظهر","النظام","فاتح","داكن",
"ألوان ديناميكية (Android 12+)","اللغة","افتراضي النظام","مفاتيح API","مفتاح API","عنوان URL الأساسي","إعدادات المحادثة","درجة الحرارة: %1$s",
"موجّه النظام الافتراضي","حول","الإصدار %1$s","تُخزَّن المفاتيح مشفّرة على هذا الجهاز وتُرسل فقط إلى المزوّد الذي تستخدمه.","إعادة تسمية المحادثة","العنوان","حذف هذه المحادثة؟","رجوع","القائمة","أنت","المساعد","استخدام هذا النموذج","السمة","يشغّل eveAI نماذج الذكاء الاصطناعي بمفاتيح API الخاصة بك."],
"es": ["Nuevo chat","Chats","Ajustes","Eliminar","Renombrar","Cancelar","Guardar","Copiar","Copiado","Detener","Enviar","Mensaje",
"¿En qué puedo ayudarte hoy?","Elige un proveedor y un modelo y empieza a chatear.","No hay clave API para %1$s. Añádela en Ajustes.","Abrir ajustes","Prompt del sistema","Instrucciones opcionales para el asistente","Modelo","Proveedor","Elegir modelo",
"Obtener modelos","Busca o escribe un ID de modelo","No hay modelos cargados. Escribe un ID manualmente u obtén la lista.","Cargando…","Error","Apariencia","Sistema","Claro","Oscuro",
"Color dinámico (Android 12+)","Idioma","Predeterminado del sistema","Claves API","Clave API","URL base","Valores del chat","Temperatura: %1$s",
"Prompt del sistema predeterminado","Acerca de","Versión %1$s","Las claves se guardan cifradas en este dispositivo y solo se envían al proveedor que uses.","Renombrar chat","Título","¿Eliminar este chat?","Atrás","Menú","Tú","Asistente","Usar este modelo","Tema","eveAI ejecuta modelos de IA con tus propias claves API."],
"fr": ["Nouveau chat","Discussions","Paramètres","Supprimer","Renommer","Annuler","Enregistrer","Copier","Copié","Arrêter","Envoyer","Message",
"Comment puis-je vous aider aujourd'hui ?","Choisissez un fournisseur et un modèle, puis commencez à discuter.","Aucune clé API pour %1$s. Ajoutez-la dans les paramètres.","Ouvrir les paramètres","Prompt système","Instructions facultatives pour l'assistant","Modèle","Fournisseur","Choisir un modèle",
"Charger les modèles","Rechercher ou saisir un ID de modèle","Aucun modèle chargé. Saisissez un ID ou chargez la liste.","Chargement…","Erreur","Apparence","Système","Clair","Sombre",
"Couleurs dynamiques (Android 12+)","Langue","Langue du système","Clés API","Clé API","URL de base","Paramètres du chat","Température : %1$s",
"Prompt système par défaut","À propos","Version %1$s","Les clés sont chiffrées sur cet appareil et envoyées uniquement au fournisseur utilisé.","Renommer le chat","Titre","Supprimer ce chat ?","Retour","Menu","Vous","Assistant","Utiliser ce modèle","Thème","eveAI exécute des modèles d'IA avec vos propres clés API."],
"in": ["Obrolan baru","Obrolan","Pengaturan","Hapus","Ganti nama","Batal","Simpan","Salin","Disalin","Hentikan","Kirim","Pesan",
"Apa yang bisa saya bantu hari ini?","Pilih penyedia dan model, lalu mulai mengobrol.","Belum ada kunci API untuk %1$s. Tambahkan di Pengaturan.","Buka Pengaturan","Prompt sistem","Instruksi opsional untuk asisten","Model","Penyedia","Pilih model",
"Ambil model","Cari atau ketik ID model","Belum ada model. Ketik ID secara manual atau ambil daftarnya.","Memuat…","Kesalahan","Tampilan","Sistem","Terang","Gelap",
"Warna dinamis (Android 12+)","Bahasa","Bawaan sistem","Kunci API","Kunci API","URL dasar","Bawaan obrolan","Suhu: %1$s",
"Prompt sistem bawaan","Tentang","Versi %1$s","Kunci disimpan terenkripsi di perangkat ini dan hanya dikirim ke penyedia yang Anda gunakan.","Ganti nama obrolan","Judul","Hapus obrolan ini?","Kembali","Menu","Anda","Asisten","Gunakan model ini","Tema","eveAI menjalankan model AI dengan kunci API Anda sendiri."],
"zh": ["新对话","对话","设置","删除","重命名","取消","保存","复制","已复制","停止","发送","消息",
"今天我能帮你做什么？","选择服务商和模型，然后开始聊天。","尚未设置 %1$s 的 API 密钥。请在设置中添加。","打开设置","系统提示词","给助手的可选指令","模型","服务商","选择模型",
"获取模型","搜索或输入模型 ID","尚未加载模型。可手动输入 ID 或获取列表。","加载中…","错误","外观","跟随系统","浅色","深色",
"动态配色 (Android 12+)","语言","跟随系统","API 密钥","API 密钥","基础 URL","对话默认设置","温度：%1$s",
"默认系统提示词","关于","版本 %1$s","密钥加密保存在本设备上，只会发送给你使用的服务商。","重命名对话","标题","删除此对话？","返回","菜单","你","助手","使用此模型","主题","eveAI 使用你自己的 API 密钥运行 AI 模型。"],
}
def esc(s): return s.replace("\\","\\\\").replace("&","&amp;").replace("<","&lt;").replace("'","\\'").replace('"','\\"')
base = os.path.join(os.path.dirname(__file__), "..", "app/src/main/res")
for lang, vals in T.items():
    assert len(vals) == len(KEYS), (lang, len(vals), len(KEYS))
    d = os.path.join(base, "values" if lang == "en" else "values-" + lang); os.makedirs(d, exist_ok=True)
    out = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>']
    if lang == "en": out.append('    <string name="app_name" translatable="false">eveAI</string>')
    out += [f'    <string name="{k}">{esc(v)}</string>' for k, v in zip(KEYS, vals)]
    out.append('</resources>')
    open(os.path.join(d, "strings.xml"), "w", encoding="utf-8").write("\n".join(out) + "\n")
print("ok", len(KEYS), "keys x", len(T), "locales")
