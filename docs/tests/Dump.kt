import app.hijricalendar.hijri.*
import app.hijricalendar.moon.*
import app.hijricalendar.calendar.CalendarModel
import app.hijricalendar.converter.DateConverter
import java.io.File
import java.time.*
fun main(a: Array<String>) {
  val out = File(a[0]).printWriter()
  val spots = File(a[1]).readLines().associate { l -> val p = l.split('\t'); p[0] to p.drop(1).map { val (x,y)=it.split(' '); Place(x.toDouble(), y.toDouble()) } }
  val places = listOf("Europe/London" to Place(51.51,-0.13), "Asia/Riyadh" to Place(21.42,39.83), "Pacific/Apia" to Place(-13.83,-171.77),
    "America/New_York" to Place(40.71,-74.01), "Asia/Jakarta" to Place(-6.2,106.85), "Europe/Oslo" to Place(69.65,18.96), "Pacific/Kiritimati" to Place(1.87,-157.4), "America/Bogota" to Place(4.6,-74.1,2600.0))
  // evenings: every 37 days 1850..2150, and dense 2026-27
  val dates = generateSequence(LocalDate.of(1850,1,3)) { it.plusDays(1237) }.takeWhile { it.year < 2150 } + generateSequence(LocalDate.of(2026,12,1)) { it.plusDays(1) }.takeWhile { it.year < 2027 || it.monthValue < 3 }
  for ((z,p) in places) { val zone = ZoneId.of(z)
    for (d in dates) {
      val e = Evenings.on(d,p,zone).crescent
      val mr = Evenings.moonriseOn(d,p,zone)?.epochSecond
      val base = "E\t$z\t${d.toEpochDay()}\t$mr\t${Evenings.newMoonOf(d,zone).epochSecond}"
      if (e==null) { out.println("$base\tnull"); continue }
      val m = VisibilityModel.entries.map { it.measures(e) }
      val s = e.skyAtBestTime
      out.println(base + "\t" + listOf(e.sunset.epochSecond,e.moonset?.epochSecond,e.state,e.altitude,e.elongation,e.newMoon.epochSecond,e.sky.sunAltitude(p),e.sky.elongation(p),e.sky.moonRadius(p),
        m[0].heightAboveSun,m[0].width,m[1].heightAboveSun,m[1].width,m[1].elongation,m[1].sideways,VisibilityModel.YALLOP.score(e),VisibilityModel.ODEH.score(e),
        VisibilityModel.YALLOP.zoneOf(e)?.letter,VisibilityModel.ODEH.zoneOf(e)?.letter,s.litSideDirection(p),e.sky.illumination,MoonPhase.of(e.sky).ordinal).joinToString("\t"))
    }
  }
  fun h(m: HijriMonth) = m.year*12+m.number-1
  val test = CrescentTest(Sighting.BY_EYE, VisibilityModel.YALLOP)
  val rules: List<Pair<String, MonthRule>> = Country.entries.map { it.code to it } + listOf("UAQ" to UmmAlQuraRule,
    "LOCAL" to SightingRule(listOf(places[0].second), test), "AFRICA" to SightingRule(spots.getValue("AFRICA"), test.copy(model=VisibilityModel.ODEH, sighting=Sighting.WITH_OPTICAL_AID)),
    "WORLD" to SightingRule(spots.getValue("WORLD"), test), "KHGT" to GlobalCalendarRule(spots.getValue("GRID_AMERICAS")),
    "CUSTOM" to SightingRule(spots.getValue("EUROPE"), CrescentTest(null, VisibilityModel.YALLOP, 3.0, 6.4)),
    "CUSTOM2" to SightingRule(spots.getValue("SA"), CrescentTest(Sighting.BY_EYE_ONCE_FOUND, VisibilityModel.ODEH, null, null, 30.0, 15.0)))
  for ((n,r) in rules) { val f=HijriMonth(1440,1); val l=HijriMonth(if (r is Country || r==UmmAlQuraRule) 1470 else 1455,12); val c=MonthCalendar(r, emptyMap(), f, l)
    generateSequence(f){it+1}.takeWhile{it<=l}.forEach { out.println("M\t$n\t${h(it)}\t${c.startOf(it).date.toEpochDay()}\t${c.startOf(it).certainty}") } }
  val today = LocalDate.of(2026,12,24)
  val known = mapOf(HijriMonth(1448,7) to ConfirmedStart(LocalDate.of(2026,12,11),"x"), HijriMonth(1448,3) to ConfirmedStart(LocalDate.of(2026,8,15), null))
  for (country in listOf(Country.UNITED_KINGDOM, Country.SAUDI_ARABIA)) for (hf in listOf(false,true)) { val m0=CalendarModel(today,country,known,true,hf)
    for (at in listOf(today, LocalDate.of(1884,1,1), LocalDate.of(2028,3,1), LocalDate.of(2076,12,31), LocalDate.of(1990,6,1))) { val m=m0.around(at)
      for (i in 0 until m.pageCount) { val p=m.page(i); for (d in p.days) out.println("C\t${country.code}\t$hf\t${at.toEpochDay()}\t$i\t${d.date.toEpochDay()}\t${h(d.hijri.month)}\t${d.hijri.day}\t${d.certainty}\t${d.events.joinToString(",")}\t${p.leadingBlanks}\t${p.weeks}\t${p.monthChanges(hf)}") } }
    if (!hf) { val y=YearAhead(today,country,known); y.bigDays.forEach { out.println("Y\t${country.code}\t${it.event}\t${it.date.toEpochDay()}\t${it.certainty}") }
      val c=DateConverter(today,country,known); for (e in -30000L..39000L step 13) { val x=c.toHijri(LocalDate.ofEpochDay(e)); out.println("D\t${country.code}\t$e\t${h(x.month)}\t${x.day}\t${c.toGregorian(x).toEpochDay()}\t${c.nextTimes(x,3).joinToString(";"){"${it.date.toEpochDay()},${h(it.hijri.month)},${it.hijri.day},${it.certainty}"}}") } } }
  for ((d,m) in listOf(LocalDate.of(2027,1,8) to VisibilityModel.YALLOP, LocalDate.of(2027,3,9) to VisibilityModel.ODEH)) { val v=VisibilityMap.of(d,m)!!
    for (r in 0 until v.rows) out.println("V\t${d.toEpochDay()}\t${m}\t$r\t" + (0 until v.columns).joinToString("") { ('a'+v[it,r].index).toString() }) }
  out.close()
}
