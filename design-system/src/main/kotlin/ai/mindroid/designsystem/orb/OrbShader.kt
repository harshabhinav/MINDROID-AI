package ai.mindroid.designsystem.orb

import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import kotlin.math.cos
import kotlin.math.sin

/**
 * The orb body as an AGSL fragment shader (Android 13+), rendered inside the normal UI
 * pipeline: no extra surface, correct blending with glass panels, paused with the UI.
 *
 * Materials, outside in:
 *  1. A titanium-coated glass shell. It reflects a procedural studio (key softbox, strip
 *     light, horizon line) through Schlick fresnel, has a polished titanium rim and a faint
 *     machined band that makes its rotation visible.
 *  2. Transparent inner layers: two concentric glass shells that catch light at their edges,
 *     seen through slight refraction.
 *  3. An electric cyan energy core: volumetric glow, a white-hot centre and filaments
 *     wrapped on a rotating inner sphere (a genuine 3D lookup).
 * Frame-constant rotations are precomputed on the CPU to keep the shader cheap on mid-range GPUs.
 */
private const val ORB_AGSL = """
uniform float2 uCenter;
uniform float uRadius;
uniform float uTime;
uniform float2 uSpinCS;
uniform float2 uCoreCS;
uniform float uActivity;
uniform float uWobble;
uniform float uAudio;
uniform float uScan;
uniform float uScanPos;
uniform float uPulse;
uniform float uTouch;
uniform float2 uTouchPos;
uniform float uCore;
layout(color) uniform half4 uMetal;
layout(color) uniform half4 uGlass;
layout(color) uniform half4 uEnergy;
layout(color) uniform half4 uHot;

float3 rotateY(float3 p, float2 cs) {
    return float3(cs.x * p.x + cs.y * p.z, p.y, -cs.y * p.x + cs.x * p.z);
}

// Fixed 0.38 rad tilt so the shell's rotation axis leans toward the viewer.
float3 tiltX(float3 p) {
    return float3(p.x, 0.9287 * p.y - 0.3709 * p.z, 0.3709 * p.y + 0.9287 * p.z);
}

// Domain-warped sine field: organic, smooth and cheap. Roughly 0..1.
float plasma(float3 p, float t) {
    float3 q = p * 2.1;
    q += 0.62 * sin(q.yzx * 1.7 + float3(t * 0.61, t * 0.47, t * 0.53));
    q += 0.36 * sin(q.zxy * 2.9 - float3(t * 0.83, t * 0.37, t * 0.71));
    float v = sin(q.x + q.y * 0.9 + q.z * 1.3);
    v += 0.6 * sin(q.y * 2.3 - q.z * 1.6 + t * 0.4);
    return clamp(v * 0.32 + 0.5, 0.0, 1.0);
}

// Studio lighting reflected by the titanium-coated shell.
float3 studio(float3 r, float3 metal) {
    float key = smoothstep(0.9, 0.99, dot(r, float3(-0.5266, 0.6223, 0.5792))) * 0.85;
    float strip = smoothstep(0.9, 0.985, dot(r, float3(0.7553, 0.1007, 0.6476))) * 0.5;
    float h = (r.y - 0.15) * 6.0;
    float horizon = exp(-h * h) * 0.16;
    float sky = clamp(r.y * 0.5 + 0.5, 0.0, 1.0);
    float3 env = metal * (0.05 + 0.2 * sky * sky);
    env += float3(0.95, 0.97, 1.0) * key;
    env += metal * (strip + horizon);
    return env;
}

// Thin bright rim where the view grazes an inner glass shell of the given radius.
float shellRim(float2 p, float radius) {
    float d = length(p) / radius;
    if (d >= 1.0) {
        return 0.0;
    }
    float rim = 1.0 - sqrt(1.0 - d * d);
    rim = rim * rim * rim * rim;
    return rim * (1.0 - smoothstep(0.985, 1.0, d));
}

half4 main(float2 fragCoord) {
    float2 uv = (fragCoord - uCenter) / uRadius;
    uv.y = -uv.y;
    float r = length(uv);
    if (r > 1.12) {
        return half4(0.0);
    }

    // Silhouette ripples gently with the voice while listening; shading follows the edge.
    float ang = atan(uv.y, uv.x);
    float edge = 1.0 + uWobble * (0.012 * sin(ang * 5.0 + uTime * 7.0) + 0.008 * sin(ang * 9.0 - uTime * 5.3));
    float aa = 1.6 / uRadius;
    float mask = 1.0 - smoothstep(edge - aa, edge + aa, r);
    if (mask <= 0.0) {
        return half4(0.0);
    }

    float2 q = uv / edge;
    float z = sqrt(max(1.0 - dot(q, q), 0.0));
    float3 n = float3(q, z);

    float3 metal = float3(uMetal.rgb);
    float3 glass = float3(uGlass.rgb);
    float3 energy = float3(uEnergy.rgb);
    float3 hot = float3(uHot.rgb);

    // ---- Interior, seen through the shell with slight refraction toward the centre ----
    float2 qi = q * (0.88 + 0.12 * z);
    float ri = length(qi);
    float3 interior = glass * (0.6 + 0.6 * z);

    // Transparent inner glass layers.
    interior += metal * (shellRim(qi, 0.76) * 0.3 + shellRim(qi, 0.52) * 0.22);

    // Energy core: volumetric glow plus filaments on a rotating inner sphere.
    float beat = sin(uTime * (2.2 + 3.5 * uActivity));
    float coreRadius = 0.27 + 0.03 * uCore * beat + 0.09 * uAudio;
    float k = ri / coreRadius;
    float glow = exp(-k * k * 1.7);
    float halo = exp(-k * k * 0.32);
    float3 innerPoint = float3(qi / 0.8, sqrt(max(1.0 - dot(qi, qi) / 0.64, 0.0)));
    float f = plasma(rotateY(innerPoint, uCoreCS) * 1.5, uTime * 1.3);
    float fd = f - 0.5;
    float filaments = (exp(-fd * fd * 900.0) + exp(-fd * fd * 120.0) * 0.25) * (1.0 - smoothstep(0.15, 0.78, ri));
    interior += energy * (halo * (0.28 + 0.4 * uActivity) + filaments * (0.2 + 0.7 * uActivity));
    interior += mix(energy, hot, 0.65) * glow * (0.75 + 0.5 * uActivity + 0.15 * uCore * beat);

    // ---- Titanium-coated outer shell ----
    float3 reflected = reflect(float3(0.0, 0.0, -1.0), n);
    float grazing = 1.0 - z;
    float fresnel = 0.08 + 0.92 * grazing * grazing * grazing * grazing * grazing;
    float3 color = interior * (1.0 - 0.8 * fresnel) + studio(reflected, metal) * (0.2 + 0.8 * fresnel);

    // Polished titanium rim, and a faint machined band that turns with the shell.
    float3 shellPoint = tiltX(rotateY(n, uSpinCS));
    float band = exp(-shellPoint.y * shellPoint.y * 900.0) * 0.18 * (0.3 + 0.7 * z);
    color += metal * (grazing * grazing * grazing * 0.5 + band);

    // Crisp specular highlight of the key light (half vector of key light and viewer).
    float nDotH = max(dot(n, float3(-0.3113, 0.3509, 0.8831)), 0.0);
    color += float3(1.0) * (pow(nDotH, 110.0) * 0.9 + pow(nDotH, 14.0) * 0.05);

    // Observing: a cyan scanning band across the glass.
    float bandDistance = (q.y - uScanPos) * 8.0;
    color += energy * exp(-bandDistance * bandDistance) * uScan * 0.55 * (0.35 + 0.65 * z);

    // Touch: localised energy under the finger.
    float2 touchDelta = q - uTouchPos;
    color += energy * uTouch * exp(-dot(touchDelta, touchDelta) * 5.0) * 0.4;

    // Completion flash.
    color += hot * uPulse * 0.22;

    float alpha = mask * mix(0.86, 1.0, smoothstep(0.0, 0.5, z));
    return half4(half3(color * alpha), half(alpha));
}
"""

@RequiresApi(33)
internal class OrbShaderRenderer {
    private val shader = RuntimeShader(ORB_AGSL)
    val brush = ShaderBrush(shader)

    fun update(animator: OrbAnimator, center: Offset, radiusPx: Float) {
        val coreAngle = -animator.spinAngle * 1.7f + 1.3f
        shader.setFloatUniform("uCenter", center.x, center.y)
        shader.setFloatUniform("uRadius", radiusPx)
        shader.setFloatUniform("uTime", animator.noiseTime)
        shader.setFloatUniform("uSpinCS", cos(animator.spinAngle), sin(animator.spinAngle))
        shader.setFloatUniform("uCoreCS", cos(coreAngle), sin(coreAngle))
        shader.setFloatUniform("uActivity", animator.energy.value)
        shader.setFloatUniform("uWobble", animator.listen.value * (0.25f + animator.audio))
        shader.setFloatUniform("uAudio", animator.listen.value * animator.audio)
        shader.setFloatUniform("uScan", animator.scan.value)
        shader.setFloatUniform("uScanPos", animator.scanPosition)
        shader.setFloatUniform("uPulse", animator.pulse)
        shader.setFloatUniform("uTouch", animator.touchGlow)
        shader.setFloatUniform("uTouchPos", animator.touchX, animator.touchY)
        shader.setFloatUniform("uCore", animator.core.value)
        shader.setColorUniform("uMetal", animator.metal.toArgb())
        shader.setColorUniform("uGlass", animator.glass.toArgb())
        shader.setColorUniform("uEnergy", animator.energyColor.toArgb())
        shader.setColorUniform("uHot", animator.hot.toArgb())
    }

    companion object {
        /** Compiles the shader, or returns null so the caller falls back to Canvas rendering. */
        fun createOrNull(): OrbShaderRenderer? = try {
            OrbShaderRenderer()
        } catch (error: RuntimeException) {
            null
        }
    }
}
