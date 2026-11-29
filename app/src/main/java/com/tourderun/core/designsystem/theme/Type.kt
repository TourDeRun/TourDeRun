package com.tourderun.core.designsystem.theme

import com.tourderun.R
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * 디자인 시스템 타이포 토큰 (tokens.json type.groups). 서체는 Pretendard(UI-01).
 *
 * 가변 폰트 파일 하나(`res/font/pretendard_variable.ttf`, SIL OFL 1.1, 라이선스는 `assets/licenses/pretendard_OFL.txt`)에서
 * 화면이 쓰는 굵기(400·500·600·700·800)를 `wght` 축으로 골라 쓴다. 굵기별 파일 5개(약 13MB)보다 작다.
 */
val TdrFontFamily: FontFamily = FontFamily(
    pretendard(FontWeight.Normal),
    pretendard(FontWeight.Medium),
    pretendard(FontWeight.SemiBold),
    pretendard(FontWeight.Bold),
    pretendard(FontWeight.ExtraBold),
)

// 가변 폰트 굵기 지정(FontVariation)은 아직 실험 API다. minSdk 26부터 지원돼 그대로 쓴다.
@OptIn(ExperimentalTextApi::class)
private fun pretendard(weight: FontWeight) = Font(
    resId = R.font.pretendard_variable,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

private fun style(size: Int, line: Int, weight: FontWeight, letterSpacing: Double = 0.0) = TextStyle(
    fontFamily = TdrFontFamily,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = letterSpacing.em,
)

@Immutable
data class TdrTypography(
    // Numerals
    /** 러닝 화면 실시간 거리 (와이어프레임은 88sp까지 키움). */
    val runHero: TextStyle = style(88, 92, FontWeight.ExtraBold, -0.03),
    val statLg: TextStyle = style(28, 34, FontWeight.ExtraBold, -0.01),
    /** 시간·페이스·결과 숫자 (22sp). */
    val statMd: TextStyle = style(22, 28, FontWeight.ExtraBold),
    val statSm: TextStyle = style(20, 26, FontWeight.ExtraBold),
    // Text
    val display: TextStyle = style(34, 40, FontWeight.ExtraBold, -0.02),
    val titleXl: TextStyle = style(24, 32, FontWeight.ExtraBold),
    val titleLg: TextStyle = style(22, 30, FontWeight.ExtraBold),
    val title: TextStyle = style(18, 26, FontWeight.Bold),
    /** 상단바 가운데 제목. */
    val topBar: TextStyle = style(17, 24, FontWeight.Bold),
    val subtitle: TextStyle = style(15, 22, FontWeight.Bold),
    val body: TextStyle = style(15, 22, FontWeight.Normal),
    val bodySm: TextStyle = style(13, 20, FontWeight.Normal),
    val label: TextStyle = style(13, 18, FontWeight.SemiBold),
    val caption: TextStyle = style(12, 16, FontWeight.Normal),
    /** 칩·강조 보조 글자. */
    val captionBold: TextStyle = style(12, 16, FontWeight.Bold),
    val micro: TextStyle = style(11, 14, FontWeight.Normal),
    /** 지도 라벨·배지. */
    val microBold: TextStyle = style(11, 14, FontWeight.Bold),
)
