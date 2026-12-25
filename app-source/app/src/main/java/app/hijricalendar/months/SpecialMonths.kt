package app.hijricalendar.months

import android.app.Activity
import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ImageSpan
import android.view.View
import android.widget.TextView
import app.hijricalendar.R
import app.hijricalendar.hijri.HijriMonth
import app.hijricalendar.hijri.SpecialMonth

/** How each kind of month looks and what it is called. The two never share a colour, a sign or a word. */
class SpecialMonthLook(val icon: Int, val textColor: Int, val name: Int)

val SpecialMonth.look: SpecialMonthLook
    get() = when (this) {
        SpecialMonth.SACRED ->
            SpecialMonthLook(R.drawable.ic_sacred_month, R.color.sacred_text, R.string.sacred_month)
        SpecialMonth.RAMADAN ->
            SpecialMonthLook(R.drawable.ic_ramadan, R.color.ramadan_text, R.string.ramadan)
    }

/** Shows the label of [month], such as "Sacred Month – Rajab", which opens what there is to know about it. Other months have none. */
fun TextView.showSpecialMonth(activity: Activity, month: HijriMonth?, onOpen: (HijriMonth) -> Unit = { MonthDrawer(activity, it).show() }) {
    val kind = month?.let(SpecialMonth::of)
    visibility = if (kind == null) View.GONE else View.VISIBLE
    if (kind == null) return
    text = when (kind) {
        SpecialMonth.SACRED -> context.getString(R.string.sacred_month_label, context.getString(MonthInfo.of(month).name))
        SpecialMonth.RAMADAN -> context.getString(R.string.ramadan_label)
    }
    contentDescription = context.getString(R.string.about_this_month, text)
    setTextColor(context.getColor(kind.look.textColor))
    setCompoundDrawablesRelativeWithIntrinsicBounds(kind.look.icon, 0, 0, 0)
    setOnClickListener { onOpen(month) }
}

/** The same label, and for the other months a quiet one, such as "About Safar". */
fun TextView.showMonth(activity: Activity, month: HijriMonth) {
    showSpecialMonth(activity, month)
    if (SpecialMonth.of(month) != null) return
    visibility = View.VISIBLE
    text = context.getString(R.string.about_month, context.getString(MonthInfo.of(month).name))
    contentDescription = text
    setTextColor(context.getColor(R.color.primary))
    setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
    setOnClickListener { MonthDrawer(activity, month).show() }
}

/** [words] about a day or month with the small sign of its kind of month in front, or unchanged if it has none. */
fun Context.withMonthSign(words: CharSequence, month: HijriMonth, textSize: Float): CharSequence {
    val kind = SpecialMonth.of(month) ?: return words
    val size = (textSize * SIGN_SIZE).toInt()
    val sign = getDrawable(kind.look.icon)!!.apply { setBounds(0, 0, size, size) }
    return SpannableStringBuilder("\u00A0\u00A0").append(words).apply {
        setSpan(ImageSpan(sign, ImageSpan.ALIGN_CENTER), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}

private const val SIGN_SIZE = 0.95f
