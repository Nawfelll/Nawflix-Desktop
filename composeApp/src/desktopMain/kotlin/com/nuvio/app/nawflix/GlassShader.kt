package com.nuvio.app.nawflix

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

private const val GLASS = """
uniform shader clear;
uniform shader frost;
uniform float2 size;
uniform float margin;
uniform float radius;
uniform float unit;
uniform float4 tint;
uniform float3 base;
uniform float lens;
uniform float shadow;
uniform float light;

// Distance to the edge of the pane, negative inside.
float edge(float2 p) {
    float2 q = abs(p) - size * 0.5 + radius;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
}

float noise(float2 p) {
    float3 q = fract(float3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float3 over(half4 c) { return float3(c.rgb) + base * (1.0 - float(c.a)); }

half4 main(float2 xy) {
    float2 p = xy - margin - size * 0.5;
    float d = edge(p);

    // A soft shadow, falling a little below.
    float away = max(edge(p - float2(0.0, 5.0 * unit)), 0.0) / (9.0 * unit);
    float dark = shadow * exp(-away * away);
    float cover = clamp(0.5 - d, 0.0, 1.0);
    if (cover <= 0.0) return half4(0.0, 0.0, 0.0, dark);

    float2 slope = float2(
        edge(p + float2(1.0, 0.0)) - edge(p - float2(1.0, 0.0)),
        edge(p + float2(0.0, 1.0)) - edge(p - float2(0.0, 1.0)));
    float2 n = slope / max(length(slope), 0.0001);

    // The edge is rounded like a drop: flat in the middle, falling off faster and faster.
    float half_side = min(size.x, size.y) * 0.5;
    float bevel = min(20.0 * unit, half_side * 0.85);
    float u = 1.0 - clamp(-d / bevel, 0.0, 1.0);
    float curve = 1.0 - sqrt(max(1.0 - u * u, 0.0));

    float2 toLight = float2(-0.5547, -0.8321);
    float facing = dot(n, toLight);

    // Light caught by the rim: strong at the top left, answered at the bottom right.
    float line = smoothstep(-1.9 * unit, -0.35 * unit, d);
    float glint = 0.10 + 0.85 * pow(max(facing, 0.0), 2.2) + 0.42 * pow(max(-facing, 0.0), 3.0);
    float glow = curve * (0.05 + 0.16 * max(facing, 0.0) + 0.09 * max(-facing, 0.0));
    glint *= light;
    glow *= light;
    float sheen = 0.055 * light * (1.0 - smoothstep(-0.5, 0.35, p.y / size.y));

    // Fine grain, slightly softened so that it reads as sanded glass and not as static.
    float2 g = floor(xy);
    float grain = noise(g) * 0.5 + (noise(g + float2(1.0, 0.0)) + noise(g + float2(0.0, 1.0))) * 0.25 - 0.5;

    if (lens < 0.5) {
        float a = clamp(tint.a + grain * 0.07, 0.0, 1.0);
        float shine = line * glint * 0.75 + glow + sheen * 0.7;
        float3 rgb = tint.rgb * a + shine;
        float alpha = clamp(a + shine, 0.0, 1.0);
        rgb = min(rgb, float3(alpha));
        return half4(half3(rgb), half(alpha)) * half(cover) + half4(0.0, 0.0, 0.0, half(dark * (1.0 - alpha) * (1.0 - cover)));
    }

    // Bending: near the edge we see what lies further in, each colour a little differently.
    float2 bend = n * curve * bevel * 1.5;
    float2 red = xy - bend * 0.90;
    float2 green = xy - bend;
    float2 blue = xy - bend * 1.12;
    float3 sharp = float3(over(clear.eval(red)).r, over(clear.eval(green)).g, over(clear.eval(blue)).b);
    float3 soft = float3(over(frost.eval(red)).r, over(frost.eval(green)).g, over(frost.eval(blue)).b);
    float3 c = mix(soft, sharp, 0.12 + 0.68 * smoothstep(0.15, 0.85, u));

    // Colours come out richer through glass.
    float grey = dot(c, float3(0.2126, 0.7152, 0.0722));
    c = max(mix(float3(grey), c, 1.45), 0.0);
    // Bright pictures are held back so that white icons stay readable.
    c *= 1.0 - 0.34 * smoothstep(0.35, 1.0, grey);
    c = mix(c, tint.rgb, tint.a);
    c += sheen + glow;
    c *= 1.0 - 0.22 * curve * max(-facing, 0.0);
    c += line * glint;
    c += grain * 0.075;
    c = clamp(c, 0.0, 1.0);
    return half4(half3(c), 1.0) * half(cover) + half4(0.0, 0.0, 0.0, half(dark * (1.0 - cover)));
}
"""

/** Compiled once, or null where the graphics engine refuses it: panes are then plain. */
private val program: RuntimeEffect? by lazy { runCatching { RuntimeEffect.makeForShader(GLASS) }.getOrNull() }

internal fun liquidGlassEffect(spec: GlassSpec): RenderEffect? {
    val effect = program ?: return null
    if (spec.width <= 0f || spec.height <= 0f) return null
    val shader = RuntimeShaderBuilder(effect).apply {
        uniform("size", spec.width, spec.height)
        uniform("margin", spec.margin)
        uniform("radius", spec.radius)
        uniform("unit", spec.unit)
        uniform("tint", spec.tint.red, spec.tint.green, spec.tint.blue, spec.tint.alpha)
        uniform("base", spec.base.red, spec.base.green, spec.base.blue)
        uniform("lens", if (spec.lens) 1f else 0f)
        uniform("shadow", spec.shadow)
        uniform("light", spec.light)
    }
    // Without a picture to bend there is nothing to blur either.
    if (!spec.lens) {
        return ImageFilter.makeRuntimeShader(shader, arrayOf("clear", "frost"), arrayOf<ImageFilter?>(null, null)).asComposeRenderEffect()
    }
    val clear = ImageFilter.makeBlur(spec.unit * .6f, spec.unit * .6f, FilterTileMode.CLAMP)
    val frost = ImageFilter.makeBlur(spec.unit * 9f, spec.unit * 9f, FilterTileMode.CLAMP)
    return ImageFilter.makeRuntimeShader(shader, arrayOf("clear", "frost"), arrayOf<ImageFilter?>(clear, frost)).asComposeRenderEffect()
}
