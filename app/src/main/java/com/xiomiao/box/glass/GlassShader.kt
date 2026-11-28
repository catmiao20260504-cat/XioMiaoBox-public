package com.xiomiao.box.glass

internal const val GLASS_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float uMargin;
uniform float uRadius;
uniform float uEdge;
uniform float uStrength;
uniform float uDispersion;
uniform float uSaturation;
uniform float uRim;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - r;
}

half4 main(float2 coord) {
    float2 hs = uSize * 0.5;
    float2 c = coord - float2(uMargin) - hs;
    float d = sdRoundBox(c, hs, uRadius);

    float e = 1.0;
    float2 n = float2(
        sdRoundBox(c + float2(e, 0.0), hs, uRadius) - sdRoundBox(c - float2(e, 0.0), hs, uRadius),
        sdRoundBox(c + float2(0.0, e), hs, uRadius) - sdRoundBox(c - float2(0.0, e), hs, uRadius));
    float nl = length(n);
    if (nl > 0.0001) {
        n = n / nl;
    } else {
        n = float2(0.0);
    }

    float depth = clamp(-d / uEdge, 0.0, 1.0);
    float k = pow(1.0 - depth, 2.5);

    float2 off = n * uStrength * uEdge * k;
    half4 cr = content.eval(coord + off * (1.0 + uDispersion));
    half4 cg = content.eval(coord + off);
    half4 cb = content.eval(coord + off * (1.0 - uDispersion));
    half3 col = half3(cr.r, cg.g, cb.b);

    half luma = dot(col, half3(0.299, 0.587, 0.114));
    col = mix(half3(luma), col, half(uSaturation));

    float2 L = normalize(float2(-0.55, -0.83));
    float facing = max(dot(n, L), 0.0) + 0.35 * max(dot(n, -L), 0.0);
    float rim = pow(1.0 - depth, 3.0) * facing * uRim;
    col += half3(half(rim));

    return half4(clamp(col, half3(0.0), half3(1.0)), half(1.0));
}
"""
