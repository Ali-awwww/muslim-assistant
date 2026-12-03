package com.qabas.app

import android.util.Log
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.qabas.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 🌟 التصنيفات المتنوعة لشريط النصائح والحِكم الذكية (Diverse Tip Categories)
 */
enum class TipCategory(
    val id: String,
    val title: String,
    val iconEmoji: String,
    val icon: ImageVector,
    val accentColor: Color,
) {
    QURAN(
        id = "quran",
        title = "آية وتفسير",
        iconEmoji = "📖",
        icon = Icons.Default.MenuBook,
        accentColor = Color(0xFF10B981), // زمردي قرآني
    ),
    SUNNAH(
        id = "sunnah",
        title = "أحاديث نبوية",
        iconEmoji = "🕌",
        icon = Icons.Default.Mosque,
        accentColor = Color(0xFFF59E0B), // ذهبي عنبري
    ),
    TAZKIYAH(
        id = "tazkiyah",
        title = "تزكية وسكينة",
        iconEmoji = "🌿",
        icon = Icons.Default.Spa,
        accentColor = Color(0xFF14B8A6), // تيركواز طمأنينة
    ),
    PRODUCTIVITY(
        id = "productivity",
        title = "الذكاء الاصطناعي للمسلم",
        iconEmoji = "🤖",
        icon = Icons.Default.Bolt,
        accentColor = Color(0xFF60A5FA), // أزرق تقني
    ),
}

/**
 * نموذج عنصر النصيحة أو الحكمة
 */
data class QabasTipItem(
    val id: String,
    val category: TipCategory,
    val text: String,
    val sourceOrBadge: String,
    val actionableHint: String? = null,
    val bukhariHadith: BukhariHadith? = null
)

/**
 * 📚 المستودع الشامل للنصائح المتنوعة والغزيرة (Quran, Sunnah, Content Creation, Tazkiyah, Tech, Developer)
 */
object QabasTipsRepository {
    val allTips: List<QabasTipItem> = listOf(
        // صحيح البخاري يُحمّل من ملف JSON المستورد محلياً.

        // ── 4. قسم التزكية والسكينة (Tazkiyah & Inner Peace) ──
        QabasTipItem(
            id = "t1",
            category = TipCategory.TAZKIYAH,
            text = "اجعل لك عملًا صالحًا خفيًا لا تطّلع عليه أعين الناس، وابتغِ به وجه الله وحده.",
            sourceOrBadge = "خبيئة الإخلاص 🕊️",
            actionableHint = "اختر عبادة تستطيع المداومة عليها في السر، كصدقة أو ركعتين أو دعاء، ولا تجعل إخفاء العمل سببًا لترك العمل المعلن المشروع."
        ),
        QabasTipItem(
            id = "t2",
            category = TipCategory.TAZKIYAH,
            text = "إذا ضاق صدرك، فالجأ إلى ذكر الله، وخذ من يومك دقائق للتسبيح والاستغفار والدعاء.",
            sourceOrBadge = "دواء القلوب 💧",
            actionableHint = "ردد أذكارًا ثابتة تعرف معناها، مثل سبحان الله والحمد لله ولا إله إلا الله والله أكبر، واجعل الذكر حاضرًا دون اعتقاد عدد أو فضل لم يثبت."
        ),
        QabasTipItem(
            id = "t3",
            category = TipCategory.TAZKIYAH,
            text = "ارضَ بقضاء الله، ولا تجعل ما فاتك يحجب عنك ما تستطيع إصلاحه والعمل له.",
            sourceOrBadge = "سكينة الرضا 🌸",
            actionableHint = "عند وقوع أمر لا تحبه، سلّم لله فيما لا تملك تغييره، وخذ بالأسباب المشروعة فيما تستطيع تغييره."
        ),
        QabasTipItem(
            id = "t4",
            category = TipCategory.TAZKIYAH,
            text = "حافظ على صلاة الضحى، واجعل لك نصيبًا من النوافل إلى جانب الفرائض.",
            sourceOrBadge = "صلاة الضحى ☀️",
            actionableHint = "ابدأ بركعتين في وقت الضحى، من بعد ارتفاع الشمس إلى قبيل الزوال، ثم زد إذا تيسر لك."
        ),
        QabasTipItem(
            id = "t5",
            category = TipCategory.TAZKIYAH,
            text = "طهّر قلبك من الحقد والحسد، ودرّب نفسك على محبة الخير للناس.",
            sourceOrBadge = "سلامة الصدر 🤍",
            actionableHint = "إذا رأيت نعمة عند غيرك فادعُ له بالبركة، واسأل الله من فضله، ولا تتبع ذلك بتمني زوال النعمة عنه."
        ),
        QabasTipItem(
            id = "t6",
            category = TipCategory.TAZKIYAH,
            text = "لا تجعل قراءتك للقرآن عادة لسان فقط؛ اقرأ بتأنٍّ، وتوقف عند المعاني، واسأل نفسك كيف تعمل بالآية.",
            sourceOrBadge = "بركة التدبر 📖",
            actionableHint = "اختر آية واحدة بعد القراءة، وافهم معناها من تفسير موثوق، ثم دوّن عملًا واحدًا تهديك إليه."
        ),
        QabasTipItem(
            id = "t7",
            category = TipCategory.TAZKIYAH,
            text = "اجعل للسحر نصيبًا من دعائك واستغفارك، ولو بدقائق يسيرة قبل الفجر.",
            sourceOrBadge = "خلوة السحر 🌙",
            actionableHint = "ابدأ بالاستيقاظ قبل الفجر بوقت قصير، وصلّ ما تيسر، واستغفر وادعُ الله؛ دون الجزم بفضائل مخصوصة لم يثبت دليلها."
        ),
        QabasTipItem(
            id = "t8",
            category = TipCategory.TAZKIYAH,
            text = "حاسب نفسك قبل النوم، ولا تنتقل إلى يوم جديد دون أن تتأمل ما أحسنت فيه وما قصّرت.",
            sourceOrBadge = "محاسبة النفس 🪞",
            actionableHint = "اسأل نفسك: ما العمل الصالح الذي أداوم عليه؟ وما الخطأ الذي أحتاج إلى إصلاحه؟ ثم ضع خطوة عملية للغد."
        ),
        QabasTipItem(
            id = "t9",
            category = TipCategory.TAZKIYAH,
            text = "إذا أخطأت، فلا تجعل التبرير يحول بينك وبين الاعتراف بالخطأ وإصلاح أثره.",
            sourceOrBadge = "الشجاعة في الاعتراف ⚖️",
            actionableHint = "سمِّ الخطأ بوضوح، واعتذر لمن تضرر، وأعد الحق إلى صاحبه إن تعلق الأمر بحقوق الناس."
        ),
        QabasTipItem(
            id = "t10",
            category = TipCategory.TAZKIYAH,
            text = "جدّد نيتك قبل أعمالك وأثناءها؛ فالعمل الواحد قد يختلف أجره باختلاف القصد.",
            sourceOrBadge = "مراقبة النية 🎯",
            actionableHint = "قبل أن تبدأ، اسأل نفسك: ما الغاية من هذا العمل؟ واجعل قصدك صالحًا، مع أداء العمل بإتقان."
        ),
        QabasTipItem(
            id = "t11",
            category = TipCategory.TAZKIYAH,
            text = "قاوم الحسد بأن تتمنى للمسلمين الخير، وأن تنشغل بإصلاح حالك بدل مقارنة أرزاقك بأرزاقهم.",
            sourceOrBadge = "مجاهدة الحسد 🌱",
            actionableHint = "عندما تقارن نفسك بغيرك، اذكر نعمة لديك، وادعُ لصاحب النعمة بالبركة، ثم اعمل على هدفك المشروع."
        ),
        QabasTipItem(
            id = "t12",
            category = TipCategory.TAZKIYAH,
            text = "التواضع لا يعني إنكار النعمة أو التقليل من قدراتك؛ بل أن تعرف الحق ولا تتعالى على الناس.",
            sourceOrBadge = "خلق التواضع 🌾",
            actionableHint = "اقبل النصيحة إذا كانت صحيحة، وانسب الفضل إلى الله، ولا تسخر من أحد أو تحتقره."
        ),
        QabasTipItem(
            id = "t13",
            category = TipCategory.TAZKIYAH,
            text = "احذر أن يصبح ثناء الناس هو الدافع الأساسي لعملك الصالح؛ واطلب بعملك رضا الله.",
            sourceOrBadge = "مقاومة الرياء 🕯️",
            actionableHint = "لا تترك العمل خوفًا من الرياء، بل صحح نيتك، واستمر في الطاعة، واستعن بالله على الإخلاص."
        ),
        QabasTipItem(
            id = "t14",
            category = TipCategory.TAZKIYAH,
            text = "لا تؤجل الطاعة أو التوبة التي تقدر عليها الآن؛ فالتسويف يراكم الأعمال ويضعف العزم.",
            sourceOrBadge = "مقاومة التسويف ⏳",
            actionableHint = "حوّل العمل إلى خطوة صغيرة محددة، وحدد وقتًا لتنفيذها اليوم بدل انتظار الوقت المثالي."
        ),
        QabasTipItem(
            id = "t15",
            category = TipCategory.TAZKIYAH,
            text = "غض البصر يبدأ بقرار واعٍ بصرف النظر عما لا يحل، والابتعاد عن أسباب تكرار النظر المحرم.",
            sourceOrBadge = "حفظ البصر 👁️",
            actionableHint = "أغلق المصدر الذي يعرض عليك المحرمات، ولا تواصل التصفح بدافع الفضول، واستبدل به محتوى نافعًا."
        ),
        QabasTipItem(
            id = "t16",
            category = TipCategory.TAZKIYAH,
            text = "احفظ لسانك من الغيبة والسخرية ونقل الكلام؛ فالكلمة مسؤولية وليست أمرًا عابرًا.",
            sourceOrBadge = "حفظ اللسان 🤐",
            actionableHint = "قبل أن تتكلم، اسأل: هل في كلامي خير؟ وإذا بدأ مجلس بالغيبة فغيّر الموضوع أو أنكر بلطف إن استطعت."
        ),
        QabasTipItem(
            id = "t17",
            category = TipCategory.TAZKIYAH,
            text = "عند الغضب، أبطئ ردّك ولا تتخذ قرارًا أو ترسل رسالة وأنت في ذروة الانفعال.",
            sourceOrBadge = "ضبط الغضب 🌊",
            actionableHint = "اسكت حتى تهدأ، واستعذ بالله، وغيّر وضعك أو ابتعد قليلًا، ثم عالج الموقف بكلام منضبط."
        ),
        QabasTipItem(
            id = "t18",
            category = TipCategory.TAZKIYAH,
            text = "أحسن الظن بالله، ولا تيأس من رحمته عند التعثر؛ واجمع بين الرجاء والعمل والتوبة.",
            sourceOrBadge = "حسن الظن بالله 🌤️",
            actionableHint = "إذا أخفقت، لا تستسلم ولا تتكل على الأماني؛ استغفر، وتعلّم من السبب، وابدأ من جديد."
        ),
        QabasTipItem(
            id = "t19",
            category = TipCategory.TAZKIYAH,
            text = "عوّد قلبك ملاحظة النعم التي اعتدت وجودها، واشكر الله عليها قولًا وعملًا.",
            sourceOrBadge = "شكر النعم 🌼",
            actionableHint = "اكتب كل يوم ثلاث نعم، واختر طريقة عملية لشكر واحدة منها، كاستعمال صحتك في نفع أو مساعدة محتاج."
        ),
        QabasTipItem(
            id = "t20",
            category = TipCategory.TAZKIYAH,
            text = "لا تجعل تكرار الذنب يدفعك إلى ترك التوبة؛ بادر بالرجوع إلى الله كلما أذنبت.",
            sourceOrBadge = "باب التوبة مفتوح 🤲",
            actionableHint = "أقلع عن الذنب، واندم عليه، واعزم بصدق ألا تعود، وردّ حقوق الناس إن تعلّق الذنب بها. وإذا عدت فجدّد التوبة."
        ),

        // ── 5. الذكاء الاصطناعي للمسلم (AI for Muslims) ──
        QabasTipItem(
            id = "ai1",
            category = TipCategory.PRODUCTIVITY,
            text = "الذكاء الاصطناعي التوليدي لا يقتصر على كتابة النصوص؛ فالنماذج متعددة الوسائط تستطيع فهم النص والصورة والصوت والفيديو ضمن تجربة واحدة.",
            sourceOrBadge = "افهم تعدد الوسائط 🧩",
            actionableHint = "يمكنك مثلاً الاستفادة منه في تلخيص محاضرة مسجلة، واستخراج أفكارها، أو شرح رسم تعليمي؛ مع مراجعة النتائج."
        ),
        QabasTipItem(
            id = "ai2",
            category = TipCategory.PRODUCTIVITY,
            text = "تتجه تطبيقات الذكاء الاصطناعي إلى الوكلاء الذكيين (AI Agents) القادرين على التخطيط وتنفيذ خطوات متعددة باستخدام الأدوات.",
            sourceOrBadge = "الوكلاء الذكيون 🤖",
            actionableHint = "كلّف الوكيل بمهمة محددة مثل تنظيم مصادر بحث أو إعداد مسودة خطة، وحدد له ما يُسمح له بفعله وراجع كل إجراء مهم قبل اعتماده."
        ),
        QabasTipItem(
            id = "ai3",
            category = TipCategory.PRODUCTIVITY,
            text = "تقنية التوليد المعزز بالاسترجاع (RAG) تربط إجابة النموذج بمصادر وملفات محددة بدلاً من الاعتماد على ذاكرته التدريبية وحدها.",
            sourceOrBadge = "الإجابة المدعومة بالمصادر 📚",
            actionableHint = "عند البحث في مسألة شرعية، اطلب النص من مصدر موثوق ورابطه وموضعه، ثم ارجع إلى المصدر الأصلي؛ وجود مرجع في الإجابة لا يضمن صحته."
        ),
        QabasTipItem(
            id = "ai4",
            category = TipCategory.PRODUCTIVITY,
            text = "اكتب طلبك للذكاء الاصطناعي بوضوح: حدّد الهدف، والسياق، والجمهور، والقيود، وشكل النتيجة المطلوبة.",
            sourceOrBadge = "هندسة الأوامر ✍️",
            actionableHint = "بدلاً من قول: اكتب عن الصبر، قل: أعد مخططاً موجزاً للشباب عن الصبر، وافصل بين الآيات والأحاديث الصحيحة، ولا تخترع مراجع."
        ),
        QabasTipItem(
            id = "ai5",
            category = TipCategory.PRODUCTIVITY,
            text = "يمكن توظيف AI في خدمة التعلم: تبسيط المفاهيم، إعداد أسئلة مراجعة، بناء خطة حفظ، والتدرب على لغة جديدة.",
            sourceOrBadge = "التعلم بمساعدة AI 🎓",
            actionableHint = "اطلب منه أن يختبر فهمك سؤالاً بعد سؤال، وأن يشرح مواضع الخطأ، ولا تجعل الإجابات الجاهزة بديلاً عن التعلم والمراجعة."
        ),
        QabasTipItem(
            id = "ai6",
            category = TipCategory.PRODUCTIVITY,
            text = "استفد من الذكاء الاصطناعي في الأعمال النافعة: تفريغ الدروس، الترجمة الأولية، إعداد وصف المحتوى، وتحسين الوصول لذوي الإعاقة.",
            sourceOrBadge = "تقنية في خدمة الخير 🌍",
            actionableHint = "راجع التفريغ والترجمة، خصوصاً أسماء الأعلام والمصطلحات الشرعية والآيات والأحاديث، قبل النشر أو المشاركة."
        ),
        QabasTipItem(
            id = "ai7",
            category = TipCategory.PRODUCTIVITY,
            text = "لا تعتمد على إجابة AI في فتوى أو حكم شرعي؛ فقد يخلط بين الأقوال أو ينسب حديثاً أو قولاً إلى غير قائله.",
            sourceOrBadge = "تحقق قبل النشر 🔎",
            actionableHint = "ارجع إلى القرآن ومصادر السنة المعتمدة وكلام أهل العلم الموثوقين، واسأل عالماً مؤهلاً في النوازل والفتاوى."
        ),
        QabasTipItem(
            id = "ai8",
            category = TipCategory.PRODUCTIVITY,
            text = "النماذج قد تنتج معلومات مختلقة بصياغة واثقة؛ وهذه الظاهرة تُعرف بالهلوسة (Hallucination).",
            sourceOrBadge = "اعرف حدود النموذج ⚠️",
            actionableHint = "تحقق من كل معلومة مؤثرة عبر مصدر مستقل، وافتح الروابط بنفسك، ولا تعتبر الاقتباس أو رقم الحديث صحيحاً لمجرد أن النموذج أورده."
        ),
        QabasTipItem(
            id = "ai9",
            category = TipCategory.PRODUCTIVITY,
            text = "قبل رفع ملف أو صورة أو تسجيل إلى خدمة AI، انتبه إلى الخصوصية وبيانات الأشخاص الموجودة فيه.",
            sourceOrBadge = "خصوصيتك أمانة 🔐",
            actionableHint = "لا ترفع كلمات المرور أو الوثائق الحساسة أو بيانات الآخرين دون إذن، وراجع إعدادات الاحتفاظ بالبيانات واستخدامها لدى الخدمة."
        ),
        QabasTipItem(
            id = "ai10",
            category = TipCategory.PRODUCTIVITY,
            text = "قارن بين أدوات الذكاء الاصطناعي بحسب المهمة، لا بحسب شهرتها؛ فقد يتفوق نموذج في البحث أو البرمجة بينما يتميز آخر بالصوت أو الصور.",
            sourceOrBadge = "اختر الأداة المناسبة 🧭",
            actionableHint = "اختبر الأدوات بعينة واحدة ومعيار واضح للدقة والجودة والخصوصية والتكلفة، وتذكر أن قدراتها وأسعارها تتغير باستمرار."
        ),

    )

    fun getTipsForUser(
        selectedCategory: TipCategory?,
        quranTips: List<QabasTipItem>,
        bukhariHadiths: List<BukhariHadith> = emptyList()
    ): List<QabasTipItem> {
        val hadithTips = bukhariHadiths.map { hadith ->
            QabasTipItem(id = hadith.id, category = TipCategory.SUNNAH, text = hadith.arabicText, sourceOrBadge = hadith.referenceLabel, bukhariHadith = hadith)
        }
        val combinedTips = allTips + quranTips + hadithTips

        return if (selectedCategory == null) {
            combinedTips
        } else {
            combinedTips.filter { it.category == selectedCategory }
        }
    }
}

/**
 * شريط النصائح والحِكم الذكي (Qabas Smart Tips & Wisdom Bar) بنمط Apple HIG Light & Dark
 */
@Composable
fun QabasSmartTipsBar(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val theme = QabasTheme.current
    val primaryColor = theme.primary

    var currentTipIndex by remember { mutableIntStateOf(0) }
    val quranTips by produceState(initialValue = emptyList<QabasTipItem>(), context) {
        value = try {
            withContext(Dispatchers.IO) { QabasQuranData.load(context) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e("QabasSmartTipsBar", "Unable to load Quran tips; the rest of the app will remain available.", error)
            emptyList()
        }
    }
    var bukhariHadiths by remember { mutableStateOf(emptyList<BukhariHadith>()) }
    LaunchedEffect(context) {
        bukhariHadiths = withContext(Dispatchers.IO) { QabasBukhariRepository.load(context) }
    }

    val availableCategories = remember { TipCategory.values().toList() }

    var selectedCategoryFilter by remember { mutableStateOf<TipCategory?>(null) }
    var isCategoryMenuExpanded by remember { mutableStateOf(false) }

    val filteredTips = remember(selectedCategoryFilter, quranTips, bukhariHadiths) {
        QabasTipsRepository.getTipsForUser(selectedCategoryFilter, quranTips, bukhariHadiths)
    }

    var isAutoRotating by remember { mutableStateOf(true) }
    var selectedTipForDialog by remember { mutableStateOf<QabasTipItem?>(null) }
    var selectedBukhariHadith by remember { mutableStateOf<BukhariHadith?>(null) }

    LaunchedEffect(filteredTips) {
        if (currentTipIndex >= filteredTips.size) {
            currentTipIndex = 0
        }
    }

    val currentTip = filteredTips.getOrNull(currentTipIndex) ?: filteredTips.firstOrNull()
    val rotationDelay = when (currentTip?.category) {
        TipCategory.QURAN, TipCategory.SUNNAH -> 12_000L
        else -> 8_000L
    }

    LaunchedEffect(isAutoRotating, filteredTips.size, selectedCategoryFilter, rotationDelay) {
        if (isAutoRotating && filteredTips.isNotEmpty()) {
            while (true) {
                delay(rotationDelay)
                currentTipIndex = (currentTipIndex + 1) % filteredTips.size
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Filter & Auto-rotate controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box {
                val selectedCategory = selectedCategoryFilter
                val selectedCategoryTitle = selectedCategory?.title ?: "كل التصنيفات"
                val selectedCategoryColor = selectedCategory?.accentColor ?: primaryColor
                val selectedCategoryCount = filteredTips.size

                Surface(
                    onClick = {
                        AppSoundManager.playClick()
                        isCategoryMenuExpanded = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = theme.cardSurface,
                    border = BorderStroke(0.5.dp, theme.separator.copy(alpha = 0.6f)),
                    shadowElevation = if (theme.isDark) 0.dp else 1.dp,
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Category,
                            contentDescription = null,
                            tint = selectedCategoryColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = selectedCategoryTitle,
                            color = theme.textPrimary,
                            fontFamily = CairoFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            maxLines = 1
                        )
                        Surface(
                            shape = CircleShape,
                            color = selectedCategoryColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = selectedCategoryCount.toString(),
                                color = selectedCategoryColor,
                                fontFamily = CairoFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Icon(
                            imageVector = if (isCategoryMenuExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isCategoryMenuExpanded) "إخفاء التصنيفات" else "عرض التصنيفات",
                            tint = theme.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = isCategoryMenuExpanded,
                    onDismissRequest = { isCategoryMenuExpanded = false },
                    shape = RoundedCornerShape(14.dp),
                    containerColor = theme.cardSurface,
                    border = BorderStroke(0.5.dp, theme.separator.copy(alpha = 0.6f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier.widthIn(min = 230.dp)
                ) {
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("✦", fontSize = 13.sp, color = primaryColor)
                                Spacer(modifier = Modifier.width(9.dp))
                                Text(
                                    text = "كل التصنيفات",
                                    color = if (selectedCategoryFilter == null) primaryColor else theme.textPrimary,
                                    fontFamily = CairoFont,
                                    fontWeight = if (selectedCategoryFilter == null) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = QabasTipsRepository.getTipsForUser(null, quranTips, bukhariHadiths).size.toString(),
                                    color = theme.textSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        },
                        onClick = {
                            AppSoundManager.playClick()
                            selectedCategoryFilter = null
                            currentTipIndex = 0
                            isCategoryMenuExpanded = false
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    )

                    availableCategories.forEach { cat ->
                        val isSelected = selectedCategoryFilter == cat
                        val catTipsCount = QabasTipsRepository.getTipsForUser(cat, quranTips, bukhariHadiths).size

                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(cat.iconEmoji, fontSize = 13.sp)
                                    Spacer(modifier = Modifier.width(9.dp))
                                    Text(
                                        text = cat.title,
                                        color = if (isSelected) cat.accentColor else theme.textPrimary,
                                        fontFamily = CairoFont,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = catTipsCount.toString(),
                                        color = if (isSelected) cat.accentColor else theme.textSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            },
                            onClick = {
                                AppSoundManager.playClick()
                                selectedCategoryFilter = cat
                                currentTipIndex = 0
                                isCategoryMenuExpanded = false
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Surface(
                onClick = {
                    AppSoundManager.playToggle()
                    val shouldRotate = !isAutoRotating
                    isAutoRotating = shouldRotate
                    Toast.makeText(
                        context,
                        if (shouldRotate) "تم استئناف التدوير التلقائي" else "تم إيقاف التدوير مؤقتاً",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                shape = RoundedCornerShape(12.dp),
                color = theme.cardSurface,
                border = BorderStroke(
                    0.5.dp,
                    if (isAutoRotating) primaryColor.copy(alpha = 0.5f) else theme.separator.copy(alpha = 0.6f)
                ),
                shadowElevation = if (theme.isDark) 0.dp else 1.dp,
                modifier = Modifier.heightIn(min = 40.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (isAutoRotating) Icons.Default.Autorenew else Icons.Default.PauseCircle,
                        contentDescription = if (isAutoRotating) "التدوير التلقائي يعمل" else "التدوير التلقائي متوقف",
                        tint = if (isAutoRotating) primaryColor else theme.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isAutoRotating) "تدوير حي" else "متوقف",
                        color = if (isAutoRotating) primaryColor else theme.textSecondary,
                        fontFamily = CairoFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Apple HIG Wisdom Ribbon Card
        if (currentTip != null) {
            val tipColor = currentTip.category.accentColor

            Surface(
                onClick = {
                    AppSoundManager.playClick()
                    if (currentTip.bukhariHadith != null) selectedBukhariHadith = currentTip.bukhariHadith
                    else selectedTipForDialog = currentTip
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = theme.cardSurface,
                shadowElevation = if (theme.isDark) 0.dp else 1.5.dp,
                border = BorderStroke(0.5.dp, theme.separator.copy(alpha = if (theme.isDark) 0.65f else 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            color = tipColor.copy(alpha = 0.13f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(currentTip.category.iconEmoji, fontSize = 11.sp)
                                Text(
                                    text = currentTip.category.title,
                                    color = tipColor,
                                    fontFamily = CairoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                AppSoundManager.playClick()
                                if (currentTip.bukhariHadith != null) selectedBukhariHadith = currentTip.bukhariHadith
                                else selectedTipForDialog = currentTip
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(tipColor.copy(alpha = 0.13f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "فتح تفاصيل النصيحة",
                                    tint = tipColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = currentTip,
                        modifier = Modifier.fillMaxWidth(),
                        transitionSpec = {
                            (slideInVertically { height -> height / 3 } + fadeIn(tween(220))).togetherWith(
                                slideOutVertically { height -> -height / 3 } + fadeOut(tween(180))
                            )
                        },
                        label = "tipBarTextAnimation"
                    ) { tip ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = tip.text,
                                color = theme.textPrimary,
                                fontFamily = if (tip.category == TipCategory.QURAN || tip.category == TipCategory.SUNNAH) AmiriFont else CairoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (tip.category == TipCategory.QURAN || tip.category == TipCategory.SUNNAH) 15.sp else 12.5.sp,
                                lineHeight = 22.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BookmarkBorder,
                                    contentDescription = null,
                                    tint = tip.category.accentColor,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = tip.sourceOrBadge,
                                    color = tip.category.accentColor,
                                    fontFamily = CairoFont,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Bukhari Hadith Detail Dialog (Apple Light & Dark)
    selectedBukhariHadith?.let { hadith ->
        val screenConfiguration = LocalConfiguration.current
        Dialog(onDismissRequest = { selectedBukhariHadith = null }) {
            Surface(
                modifier = Modifier
                    .width((screenConfiguration.screenWidthDp * 0.92f).dp)
                    .padding(vertical = 10.dp),
                shape = RoundedCornerShape(22.dp),
                color = theme.cardSurface,
                border = BorderStroke(0.5.dp, theme.separator.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = (screenConfiguration.screenHeightDp * 0.85f).dp)
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "صحيح البخاري",
                            color = TipCategory.SUNNAH.accentColor,
                            fontFamily = CairoFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { selectedBukhariHadith = null },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = theme.textSecondary)
                        }
                    }
                    Surface(
                        color = theme.secondarySurface.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = hadith.arabicText,
                            color = theme.textPrimary,
                            fontFamily = AmiriFont,
                            fontSize = 21.sp,
                            lineHeight = 34.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        )
                    }
                    hadith.book.takeIf { it.isNotBlank() }?.let { Text("الكتاب: $it", color = theme.textPrimary, fontFamily = CairoFont, fontSize = 13.sp) }
                    hadith.chapterNumber.takeIf { it.isNotBlank() }?.let { Text("رقم الباب: $it", color = theme.textSecondary, fontFamily = CairoFont, fontSize = 13.sp) }
                    hadith.chapterTitleArabic.takeIf { it.isNotBlank() }?.let { Text("عنوان الباب: $it", color = theme.primary, fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    hadith.englishText.takeIf { it.isNotBlank() }?.let { Text(it, color = theme.textSecondary, fontSize = 13.sp, lineHeight = 21.sp) }
                    hadith.grade.takeIf { it.isNotBlank() }?.let { Text("الدرجة: $it", color = theme.primary, fontFamily = CairoFont, fontSize = 13.sp) }
                    hadith.inBookReference.takeIf { it.isNotBlank() }?.let { Text("المرجع داخل الكتاب: $it", color = theme.textSecondary, fontFamily = CairoFont, fontSize = 12.sp) }
                    hadith.reference.takeIf { it.isNotBlank() }?.let { Text("المرجع: $it", color = theme.textSecondary, fontSize = 11.5.sp) }

                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(hadith.arabicText))
                            Toast.makeText(context, "تم نسخ نص الحديث", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, theme.separator),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("نسخ نص الحديث", fontFamily = CairoFont, color = theme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Compact Scrollable Tip / Verse Dialog (Apple Light & Dark)
    if (selectedTipForDialog != null) {
        val tip = selectedTipForDialog!!
        val tipColor = tip.category.accentColor
        val isScripture = tip.category == TipCategory.QURAN || tip.category == TipCategory.SUNNAH
        val screenConfiguration = LocalConfiguration.current

        Dialog(onDismissRequest = { selectedTipForDialog = null }) {
            Surface(
                modifier = Modifier
                    .width((screenConfiguration.screenWidthDp * 0.92f).dp)
                    .padding(vertical = 10.dp),
                shape = RoundedCornerShape(22.dp),
                color = theme.cardSurface,
                border = BorderStroke(0.5.dp, theme.separator.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = (screenConfiguration.screenHeightDp * 0.85f).dp)
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            color = tipColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(tip.category.iconEmoji, fontSize = 15.sp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tip.category.title,
                                    color = tipColor,
                                    fontFamily = CairoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                )
                            }
                        }


                        IconButton(
                            onClick = { selectedTipForDialog = null },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(theme.secondarySurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "إغلاق التفاصيل",
                                    tint = theme.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        color = theme.secondarySurface.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = tip.text,
                                color = theme.textPrimary,
                                fontFamily = if (isScripture) AmiriFont else CairoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isScripture) 20.sp else 16.sp,
                                lineHeight = if (isScripture) 32.sp else 25.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )

                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = theme.separator.copy(alpha = 0.6f)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BookmarkBorder,
                                    contentDescription = null,
                                    tint = theme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = (if (tip.category == TipCategory.QURAN) "موضع الآية: " else "المصدر والتصنيف: ") + tip.sourceOrBadge,
                                    color = theme.primary,
                                    fontFamily = CairoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    if (!tip.actionableHint.isNullOrBlank()) {
                        Surface(
                            color = theme.primary.copy(alpha = if (theme.isDark) 0.14f else 0.08f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(0.5.dp, theme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Surface(
                                        color = theme.primary.copy(alpha = 0.16f),
                                        shape = CircleShape
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lightbulb,
                                            contentDescription = null,
                                            tint = theme.primary,
                                            modifier = Modifier.padding(6.dp).size(18.dp)
                                        )
                                    }
                                    Text(
                                        text = if (tip.category == TipCategory.QURAN) "التفسير الميسر" else "التوجيه والفائدة العملية",
                                        color = theme.primary,
                                        fontFamily = CairoFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                                Text(
                                    text = tip.actionableHint,
                                    color = theme.textPrimary,
                                    fontFamily = NotoSansFont,
                                    fontSize = 13.sp,
                                    lineHeight = 22.sp,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                AppSoundManager.playSuccess()
                                val copyText = listOfNotNull(
                                    tip.text,
                                    "— " + tip.sourceOrBadge,
                                    tip.actionableHint?.takeIf { it.isNotBlank() },
                                    "(عبر استوديو خادم المسلم)"
                                ).joinToString("\n\n")
                                clipboardManager.setText(AnnotatedString(copyText))
                                Toast.makeText(context, "تم نسخ النص إلى الحافظة بنجاح", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.primary,
                                contentColor = theme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "نسخ النص",
                                fontFamily = CairoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                    }
                }
            }
        }
    }
}
