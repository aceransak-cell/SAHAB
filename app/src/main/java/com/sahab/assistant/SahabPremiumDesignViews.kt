package com.sahab.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Native Android Canvas renderers for the five premium Sahab identities. */
internal class SahabNebulaBloomView(context: Context) : SahabAnimatedHologramView(context) {
    private val rose=0xFFF9A8D4.toInt(); private val lavender=0xFFC4B5FD.toInt()
    private val gold=0xFFFCD34D.toInt(); private val cream=0xFFFEF3C7.toInt()
    override fun drawDesign(canvas: Canvas,cx: Float,cy: Float,radius: Float,phase: Float,energy: Float) {
        drawGlow(canvas,cx,cy,radius*2.5f,lavender,30+(energy*25).toInt())
        for(layer in 0..2) for(i in 0 until 12) {
            val angle=phase*(if(layer==1) -0.12f else 0.1f)+i*PI.toFloat()/6f+layer*0.16f
            val len=radius*(1.35f-layer*0.23f)*(0.85f+energy*0.2f); val w=radius*(0.22f-layer*0.035f)
            canvas.save(); canvas.rotate(angle*180f/PI.toFloat(),cx,cy)
            path.reset(); path.moveTo(cx,cy)
            path.cubicTo(cx-w,cy-len*0.3f,cx-w*0.72f,cy-len*0.82f,cx,cy-len)
            path.cubicTo(cx+w*0.9f,cy-len*0.8f,cx+w,cy-len*0.3f,cx,cy); path.close()
            fillPaint.shader=LinearGradient(cx,cy,cx,cy-len,if(layer==1) gold else rose,if(layer==2) cream else lavender,Shader.TileMode.CLAMP)
            fillPaint.alpha=155+(energy*65).toInt(); canvas.drawPath(path,fillPaint); fillPaint.shader=null
            strokePaint.color=cream; strokePaint.alpha=65; strokePaint.strokeWidth=dp(0.8f); canvas.drawPath(path,strokePaint)
            canvas.restore()
        }
        drawGradientDisc(canvas,cx,cy,radius*(0.27f+energy*0.06f),intArrayOf(0xFFFFFFFF.toInt(),cream,gold,0x00FCD34D))
        for(i in 0 until 8) { val a=phase*0.25f+i*PI.toFloat()/4f; drawDot(canvas,cx+cos(a)*radius*0.22f,cy+sin(a)*radius*0.22f,1.8f,0xFFFFFFFF.toInt(),190) }
        drawWaveform(canvas,cx,cy+radius*1.48f,radius,phase,energy,rose,25)
    }
}

internal class SahabQuantumLatticeView(context: Context) : SahabAnimatedHologramView(context) {
    private val indigo=0xFF6366F1.toInt(); private val teal=0xFF14B8A6.toInt(); private val silver=0xFFE2E8F0.toInt()
    override fun drawDesign(canvas: Canvas,cx: Float,cy: Float,radius: Float,phase: Float,energy: Float) {
        data class P(val x: Float,val y: Float,val z: Float)
        data class Q(val x: Float,val y: Float,val d: Float)
        val nodes=ArrayList<P>(64)
        for(x in 0..3) for(y in 0..3) for(z in 0..3) nodes.add(P(x-1.5f,y-1.5f,z-1.5f))
        val ry=phase*0.3f; val rx=sin(phase*0.22f)*0.34f
        val points=nodes.map { n ->
            val x=n.x*cos(ry)+n.z*sin(ry); val z1=-n.x*sin(ry)+n.z*cos(ry)
            val y=n.y*cos(rx)-z1*sin(rx); val z=n.y*sin(rx)+z1*cos(rx)+6f
            val f=radius*0.82f/z; Q(cx+x*f,cy-y*f,z)
        }
        drawGlow(canvas,cx,cy,radius*2.4f,indigo,30+(energy*24).toInt())
        for(i in nodes.indices) for(j in i+1 until nodes.size) {
            val a=nodes[i]; val b=nodes[j]
            if(kotlin.math.abs(a.x-b.x)+kotlin.math.abs(a.y-b.y)+kotlin.math.abs(a.z-b.z)==1f) {
                val p=points[i]; val q=points[j]
                drawLine(canvas,p.x,p.y,q.x,q.y,silver,0.75f,32)
                val t=(phase*0.18f+(i%7)*0.13f)%1f
                drawDot(canvas,p.x+(q.x-p.x)*t,p.y+(q.y-p.y)*t,2f+energy,teal,175)
            }
        }
        points.forEachIndexed { i,p -> val s=(2.2f+energy*2f)/(p.d*0.22f); drawGlow(canvas,p.x,p.y,s*4f,if(i%3==0) teal else indigo,36); drawDot(canvas,p.x,p.y,s,silver,225) }
        drawWaveform(canvas,cx,cy+radius*1.46f,radius,phase,energy,teal,25)
    }
}

internal class SahabSilkVortexView(context: Context) : SahabAnimatedHologramView(context) {
    private val gold=0xFFFBBF24.toInt(); private val cream=0xFFFEF3C7.toInt(); private val bronze=0xFFD97706.toInt()
    override fun drawDesign(canvas: Canvas,cx: Float,cy: Float,radius: Float,phase: Float,energy: Float) {
        drawGlow(canvas,cx,cy,radius*2.5f,gold,32+(energy*25).toInt())
        for(i in 0 until 72) {
            val start=i*2f*PI.toFloat()/72f; val twist=2.2f+(i%9)*0.31f; path.reset()
            for(step in 0..54) {
                val t=step/54f; val a=start+phase*0.2f+t*twist*2f*PI.toFloat()
                val r=radius*(0.28f+(i%11)*0.065f)*(1f-t*0.36f)*(0.9f+energy*0.16f)
                val x=cx+cos(a)*r; val y=cy+sin(a)*r*0.48f+(t-0.5f)*radius*((i%7)-3)*0.1f
                if(step==0) path.moveTo(x,y) else path.lineTo(x,y)
            }
            strokePaint.color=when(i%3){0->gold;1->cream;else->bronze}; strokePaint.alpha=55+(energy*80).toInt()
            strokePaint.strokeWidth=dp(if(i%8==0) 1.5f else 0.75f); canvas.drawPath(path,strokePaint)
        }
        drawGradientDisc(canvas,cx,cy,radius*(0.3f+energy*0.07f),intArrayOf(0xFFFFFFFF.toInt(),cream,gold,0x00D97706))
        drawDot(canvas,cx,cy,radius*0.07f,0xFFFFFFFF.toInt(),245)
        drawWaveform(canvas,cx,cy+radius*1.42f,radius,phase,energy,gold,25)
    }
}

internal class SahabObsidianEchoView(context: Context) : SahabAnimatedHologramView(context) {
    private val emerald=0xFF10B981.toInt(); private val antique=0xFFCA8A04.toInt(); private val smoke=0xFF71717A.toInt()
    override fun drawDesign(canvas: Canvas,cx: Float,cy: Float,radius: Float,phase: Float,energy: Float) {
        val rx=radius*1.52f; val ry=radius*0.70f
        drawGlow(canvas,cx,cy,radius*2.5f,emerald,25+(energy*26).toInt())
        rect.set(cx-rx,cy-ry,cx+rx,cy+ry)
        fillPaint.shader=RadialGradient(cx-rx*0.25f,cy-ry*0.35f,rx*1.35f,intArrayOf(0xFF252525.toInt(),0xFF0B1110.toInt(),0xFF020303.toInt()),null,Shader.TileMode.CLAMP)
        canvas.drawOval(rect,fillPaint); fillPaint.shader=null
        canvas.save(); val clip=Path().apply { addOval(rect,Path.Direction.CW) }; canvas.clipPath(clip)
        for(i in 0 until 8) {
            val p=(phase*0.11f+i*0.125f)%1f; val r=radius*(0.16f+p*1.55f)
            rect.set(cx-r,cy-r*0.46f,cx+r,cy+r*0.46f); strokePaint.color=if(i%2==0) emerald else antique
            strokePaint.alpha=((1f-p)*(55f+energy*100f)).toInt(); strokePaint.strokeWidth=dp(1.1f+(1f-p)); canvas.drawOval(rect,strokePaint)
        }
        for(i in 0 until 5) { val x=cx-rx+(i/4f)*rx*2f; drawLine(canvas,x,cy-ry*0.8f,x+rx*0.18f,cy+ry*0.8f,smoke,0.65f,32) }
        canvas.restore()
        rect.set(cx-rx,cy-ry,cx+rx,cy+ry); strokePaint.color=antique; strokePaint.alpha=130; strokePaint.strokeWidth=dp(1.2f); canvas.drawOval(rect,strokePaint)
        drawGradientDisc(canvas,cx,cy,radius*0.19f,intArrayOf(0xFFFFFFFF.toInt(),emerald,0xFF064E3B.toInt(),0x00064E3B))
        drawWaveform(canvas,cx,cy+radius*1.2f,radius,phase,energy,emerald,25)
    }
}

internal class SahabAuroraPrismView(context: Context) : SahabAnimatedHologramView(context) {
    private val palette=intArrayOf(0xFF34D399.toInt(),0xFF67E8F9.toInt(),0xFFA78BFA.toInt(),0xFFF0ABFC.toInt(),0xFFFCD34D.toInt())
    override fun drawDesign(canvas: Canvas,cx: Float,cy: Float,radius: Float,phase: Float,energy: Float) {
        val r=radius*(0.92f+energy*0.08f)
        val p=Array(3) { i -> val a=phase*0.1f+i*2f*PI.toFloat()/3f-PI.toFloat()/2f; floatArrayOf(cx+cos(a)*r,cy+sin(a)*r) }
        drawGlow(canvas,cx,cy,radius*2.6f,palette[2],30+(energy*26).toInt())
        for(i in palette.indices) { val t=i/(palette.size-1f); val sy=p[1][1]+(p[0][1]-p[1][1])*t; drawLine(canvas,p[2][0],sy,cx+radius*3f,sy+(t-0.5f)*radius*(2.2f+energy),palette[i],1.8f,85+(energy*70).toInt()) }
        path.reset(); path.moveTo(p[0][0],p[0][1]); path.lineTo(p[1][0],p[1][1]); path.lineTo(p[2][0],p[2][1]); path.close()
        fillPaint.shader=LinearGradient(cx-r,cy-r,cx+r,cy+r,intArrayOf(0x5578E8F9,0x55A78BFA,0x55F0ABFC),null,Shader.TileMode.CLAMP)
        canvas.drawPath(path,fillPaint); fillPaint.shader=null
        strokePaint.color=0xFFE0F7FA.toInt(); strokePaint.alpha=190; strokePaint.strokeWidth=dp(1.8f); canvas.drawPath(path,strokePaint)
        for(i in 0 until 18) { val a=phase*0.12f+i*2f*PI.toFloat()/18f; val d=r*(1.12f+(i%4)*0.17f); drawDot(canvas,cx+cos(a)*d,cy+sin(a)*d*0.55f,1.5f,palette[i%palette.size],110) }
        drawGradientDisc(canvas,cx,cy,radius*0.14f,intArrayOf(0xFFFFFFFF.toInt(),palette[1],palette[2],0x00A78BFA))
        drawWaveform(canvas,cx,cy+radius*1.38f,radius,phase,energy,palette[0],25)
    }
}
