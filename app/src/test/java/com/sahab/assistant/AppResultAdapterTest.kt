package com.sahab.assistant
import org.junit.Assert.assertEquals
import org.junit.Test
class AppResultAdapterTest {
 @Test fun ranksSemanticCandidates() {
  val items=listOf(AppResultAdapter.Candidate("الإعدادات","Button","toolbar_settings",10,0),AppResultAdapter.Candidate("قناة التقنية","RecyclerView","video_result_title",80,0),AppResultAdapter.Candidate("بحث","Button","search_button",5,0))
  assertEquals("قناة التقنية",AppResultAdapter.rank("com.google.android.youtube",items).first().label)
 }
 @Test fun penalizesSearchChromeWhenRankingSearchResults() {
  val items=listOf(
   AppResultAdapter.Candidate("بحث","Button","search_button",10,0),
   AppResultAdapter.Candidate("قناة التقنية","RecyclerView","video_result_title",80,0)
  )
  assertEquals("قناة التقنية",AppResultAdapter.rank("com.google.android.youtube",items).first().label)
 }
 @Test fun combinesTextFromOneResultContainerWithoutRepeatingLabels() {
  assertEquals("عنوان الفيديو · اسم القناة", AppResultAdapter.combineLabels(
   listOf(" عنوان الفيديو ", "اسم القناة", "عنوان الفيديو")
  ))
 }
 @Test fun preservesReadingOrderForUnknownApps() {
  val items=listOf(AppResultAdapter.Candidate("الثاني","Button","",90,0),AppResultAdapter.Candidate("الأول","Button","",20,0))
  assertEquals(listOf("الأول","الثاني"),AppResultAdapter.rank("unknown",items).map{it.label})
 }
}
