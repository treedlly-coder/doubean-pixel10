package com.github.bumblebee202111.doubean.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.bumblebee202111.doubean.core.theme.DoubeanTheme
import java.util.Locale
import java.text.NumberFormat

internal fun unratedLabel(votes: Int) = if (votes > 0)
    "暂无评分 · ${NumberFormat.getIntegerInstance(Locale.CHINA).format(votes)} 人评价" else "暂无评分"

@Composable
internal fun RatingSummary(score:String, votes:Int, parts:List<Double>, growth:Animatable<Float,AnimationVector1D>, active:Int, select:(Int)->Unit) {
    val colors=MaterialTheme.colorScheme
    val valid=score.toDoubleOrNull()?.takeIf { it>0 && it<=10 }
    val comments = Modifier.clickable(onClickLabel="查看热门短评",role=Role.Button) { select(0) }
    if (valid==null || parts.size!=5) {
        Surface(shape=MaterialTheme.shapes.extraLarge,color=colors.surfaceContainerLow) {
            Box(Modifier.fillMaxWidth().then(comments).heightIn(min=48.dp).padding(10.dp),
                contentAlignment=Alignment.Center) { Score(score,votes) }
        }
        return
    }
    LaunchedEffect(growth) { if (growth.value<1f) growth.animateTo(1f,tween(280,easing=LinearEasing)) }
    val large=LocalDensity.current.fontScale>1.28f
    val scoreText=remember(valid) { "%.1f".format(Locale.ROOT,valid) }
    val left=lerp(colors.surface,colors.tertiaryContainer,.49f)
    val right=lerp(colors.surface,colors.secondaryContainer,.33f)
    val peak=remember(parts) { parts.indexOf(parts.max())+1 }
    val brand=DoubeanTheme.extendedColors
    val number:@Composable ()->Unit = {
        Rosette(brand.ratingBadge,78.dp) {
            Text(scoreText,color=brand.onRatingBadge,fontWeight=FontWeight.Black,
                fontSize=with(LocalDensity.current) { (if (valid>=9.95) 24.dp else 30.dp).toSp() })
        }
    }
    val countLabel=remember(votes) { NumberFormat.getIntegerInstance(Locale.CHINA).format(votes)+" 人评价" }
    val label:@Composable ()->Unit = {
        if (votes>0) Text(countLabel,
            style=MaterialTheme.typography.labelMedium,textAlign=TextAlign.Center)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked=large || maxWidth<320.dp
        val bars:@Composable (Modifier)->Unit = { modifier ->
            Column(modifier.motionRate(growth.isRunning).clip(RoundedCornerShape(24.dp)).background(right).padding(horizontal=8.dp)) {
                for (star in 5 downTo 1) {
                    val fraction=parts[star-1]
                    val percent=remember(fraction) {
                        if (fraction>0 && fraction<.0005) "<0.1%" else "%.1f%%".format(Locale.ROOT,fraction*100)
                    }
                    val chosen=star==active
                    Row(Modifier.fillMaxWidth().clip(CircleShape)
                        .then(if (chosen) Modifier.background(colors.primaryContainer)
                            .border(1.dp,colors.primary,CircleShape) else Modifier)
                        .clickable(onClickLabel="筛选${star}星短评") { select(star) }
                        .semantics { contentDescription="${star}星，占比$percent"; selected=chosen }
                        .heightIn(min=48.dp).padding(horizontal=4.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        val textColor=if (chosen) colors.onPrimaryContainer else colors.onSurface
                        Text("${star}星",style=MaterialTheme.typography.labelMedium,color=textColor)
                        val ink=if (chosen) colors.onPrimaryContainer else if (star==peak) colors.primary else colors.primary.copy(alpha=.67f)
                        val height by animateDpAsState(if (chosen) 13.dp else if (star==peak) 11.dp else 8.dp,label="星级强调")
                        Canvas(Modifier.weight(1f).height(height).clip(CircleShape).background(ink.copy(alpha=.12f))) {
                            val r=size.height/2
                            val t=((growth.value-(5-star)*.045f)/.82f).coerceIn(0f,1f)
                            val eased=1f-(1f-t)*(1f-t)*(1f-t)
                            val width = size.width*fraction.toFloat()*eased
                            drawRoundRect(ink,size=size.copy(width=if (width>0f) width.coerceAtLeast(1f) else 0f),
                                cornerRadius=androidx.compose.ui.geometry.CornerRadius(r,r))
                        }
                        Text(percent,Modifier.widthIn(min=44.dp),style=MaterialTheme.typography.labelMedium,
                            color=textColor,fontWeight=if(chosen || star==peak) FontWeight.Bold else FontWeight.Normal,textAlign=TextAlign.End)
                    }
                }
            }
        }
        if (stacked) Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(left).then(comments).padding(12.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                number()
                Column(Modifier.weight(1f)) { Text("豆瓣评分",style=MaterialTheme.typography.titleSmall); label() }
            }
            bars(Modifier.fillMaxWidth())
        } else Row(Modifier.height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Column(Modifier.fillMaxHeight().weight(.36f).clip(RoundedCornerShape(24.dp)).background(left).then(comments).padding(6.dp),
                verticalArrangement=Arrangement.spacedBy(18.dp, Alignment.CenterVertically),horizontalAlignment=Alignment.CenterHorizontally) {
                Text("豆瓣评分",style=MaterialTheme.typography.titleSmall)
                number()
                label()
            }
            bars(Modifier.weight(.64f))
        }
    }
}
