package com.tourderun.core.ui

import androidx.annotation.DrawableRes
import com.tourderun.R

/**
 * 지역 카드 대표 사진 (EXT-01, M-07). S17 도감·S18 카드 상세·스테이지 클리어 연출이 같이 쓴다.
 * 사진은 `res/drawable-nodpi/region_<도시 ID>.webp`(긴 변 1080px 이하). 도시 ID는 경로 도시 ID와 같다.
 *
 * @return 사진이 없는 도시면 null(화면은 "대표 사진" 자리표시를 그린다)
 */
@DrawableRes
fun regionPhotoRes(cityId: String): Int? = when (cityId) {
    "seoul" -> R.drawable.region_seoul
    "anyang" -> R.drawable.region_anyang
    "osan" -> R.drawable.region_osan
    "cheonan" -> R.drawable.region_cheonan
    "sejong" -> R.drawable.region_sejong
    "yeongdong" -> R.drawable.region_yeongdong
    "daegu" -> R.drawable.region_daegu
    "busan" -> R.drawable.region_busan
    else -> null
}
