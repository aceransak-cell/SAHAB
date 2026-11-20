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
 @Test fun preservesReadingOrderWhenGenericSignalsAreEqual() {
  val items=listOf(AppResultAdapter.Candidate("الثاني","Button","",90,0),AppResultAdapter.Candidate("الأول","Button","",20,0))
  assertEquals(listOf("الأول","الثاني"),AppResultAdapter.rank("unknown",items).map{it.label})
 }
 @Test fun genericProfilePrefersResultRowsOverToolbar() {
  val items=listOf(
   AppResultAdapter.Candidate("الإعدادات","Toolbar","toolbar_settings",5,0),
   AppResultAdapter.Candidate("مقال عن الفضاء","RecyclerView","article_result",100,0)
  )
  assertEquals("مقال عن الفضاء",AppResultAdapter.rank("unknown",items).first().label)
 }
 @Test fun ranksTikTokVideosAheadOfNavigation() {
  val items=listOf(
   AppResultAdapter.Candidate("الرئيسية","Button","bottom_navigation_home",5,0),
   AppResultAdapter.Candidate("شرح علمي","RecyclerView","video_result",100,0)
  )
  assertEquals("شرح علمي",AppResultAdapter.rank("com.zhiliaoapp.musically",items).first().label)
 }
}
