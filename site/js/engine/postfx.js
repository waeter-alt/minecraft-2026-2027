// Passe d'étalonnage maison (DESIGN §1.5, étape 3) : un seul ShaderPass, en linéaire HDR,
// avant l'OutputPass (tone mapping Neutral + sRGB).
import * as THREE from 'three';

export const GradeShader = {
  name: 'GradeShader',
  uniforms: {
    tDiffuse: { value: null },
    uTime: { value: 0 },
    uLift: { value: new THREE.Color('#2a1408').convertSRGBToLinear() },
    uLiftAmt: { value: 0.06 },
    uSat: { value: 1.12 },
    uContrast: { value: 1.05 },
    uVignette: { value: 0.35 },
    uAspect: { value: 16 / 9 },
    uGrain: { value: 0.02 },
    uRes: { value: new THREE.Vector2(1, 1) },
    uFade: { value: 1 },
  },
  vertexShader: /* glsl */ `
    varying vec2 vUv;
    void main() {
      vUv = uv;
      gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
    }
  `,
  fragmentShader: /* glsl */ `
    uniform sampler2D tDiffuse;
    uniform float uTime, uLiftAmt, uSat, uContrast, uVignette, uAspect, uGrain, uFade;
    uniform vec3 uLift;
    uniform vec2 uRes;
    varying vec2 vUv;

    float hash(vec2 p) {
      p = fract(p * vec2(123.34, 456.21));
      p += dot(p, p + 45.32);
      return fract(p.x * p.y);
    }

    void main() {
      vec4 src = texture2D(tDiffuse, vUv);
      vec3 c = max(src.rgb, 0.0);
      float l = dot(c, vec3(0.2126, 0.7152, 0.0722));

      // Ombres réchauffées : on remonte légèrement les noirs vers un brun chaud.
      c += uLift * uLiftAmt * 4.0 * (1.0 - smoothstep(0.0, 0.35, l));

      // Saturation, puis contraste autour du gris moyen (0.18 en linéaire).
      l = dot(c, vec3(0.2126, 0.7152, 0.0722));
      c = max(mix(vec3(l), c, uSat), 0.0);
      c = 0.18 * pow(c / 0.18 + 1e-5, vec3(uContrast));

      // Vignette ovale et douce.
      vec2 p = (vUv - 0.5) * vec2(uAspect, 1.0);
      float r = length(p) / (0.5 * sqrt(uAspect * uAspect + 1.0));
      float vig = 1.0 - uVignette * smoothstep(0.35, 1.05, r);
      c *= vig;

      // Grain animé, plus présent dans les tons moyens.
      if (uGrain > 0.0) {
        float n = hash(vUv * uRes + fract(uTime * 7.31) * 113.0) - 0.5;
        c += n * uGrain * (0.25 + min(l, 1.0));
      }

      gl_FragColor = vec4(c * uFade, src.a);
    }
  `,
};
