# GLSL 150 不可用名索引（Minecraft 1.21.1 Core Shader / Iris）

适用范围：`src/main/resources/assets/lensouls/shaders/core/*.fsh`、`*.vsh`（`#version 150`）。  
写自定义函数、全局变量或局部变量时**不要占用**下列名称；否则在原版 / Iris 编译着色器时会直接抛 `ShaderCompileException`，导致客户端卡在资源加载界面进不去游戏。

> 本索引因 `dawn_core.fsh` 定义 `float noise2(vec2)` 触发 `ERROR: 'noise2' : overloaded functions must have the same return type` 建立。

---

## 1. 最容易误撞的 GLSL 150 内置函数名

GLSL 允许函数重载，但**参数列表相同、返回类型不同会直接编译失败**；同名重载也极易在 Iris 预处理管线中引发冲突，自定义辅助函数一律加前缀避让。

| 类别 | 不可直接同名的内置函数 | 推荐安全命名 |
|---|---|---|
| **噪声（最高危）** | `noise1`、`noise2`、`noise3`、`noise4`（GLSL 150 内置，返回 `float/vec2/vec3/vec4`） | `vnoise2`、`vnoise3`、`hash21`、`hash31`、`fbm2`、`fbm3`、`simplex2` |
| **插值与钳位** | `mix`、`step`、`smoothstep`、`clamp`、`fract`、`mod`、`floor`、`ceil`、`round`、`trunc`、`sign`、`abs`、`min`、`max` | `remap`、`easeOut`、`sstep`、`wrap01` |
| **几何与向量** | `length`、`distance`、`dot`、`cross`、`normalize`、`faceforward`、`reflect`、`refract` | `len2`、`ringDist`、`circDist`、`dirNorm` |
| **三角与指数** | `sin`、`cos`、`tan`、`asin`、`acos`、`atan`、`sinh`、`cosh`、`tanh`、`pow`、`exp`、`log`、`exp2`、`log2`、`sqrt`、`inversesqrt`、`radians`、`degrees` | 加语义前缀（如 `waveSin`、`safePow`） |
| **采样与纹理** | `texture`、`textureSize`、`textureProj`、`textureLod`、`textureOffset`、`texelFetch`、`texelFetchOffset`、`textureProjOffset`、`textureLodOffset`、`textureProjLod`、`textureProjLodOffset`、`textureGrad`、`textureGradOffset`、`textureProjGrad`、`textureProjGradOffset`、旧版 `texture1D/2D/3D/Cube`、`shadow1D/2D` | `sampleMist`、`evalRing`、`fetchGlow` |
| **偏导与矩阵** | `dFdx`、`dFdy`、`fwidth`、`matrixCompMult`、`outerProduct`、`transpose`、`determinant`、`inverse` | 加语义前缀 |
| **位/比较** | `lessThan`、`lessThanEqual`、`greaterThan`、`greaterThanEqual`、`equal`、`notEqual`、`any`、`all`、`not` | 加语义前缀 |

---

## 2. GLSL 150 关键字与未来保留字（禁止作任何标识符）

### 2.1 常见容易随手拿来当变量/参数名的保留字

**这些词在 Java / JS 里很常用，在 GLSL 150 里是保留字，直接报错：**

- `input`、`output`（常用 `inVal` / `outVal` / `res` 替代）
- `sample`（常用 `smp` / `sVal` 替代）
- `filter`（常用 `flt` / `mask` 替代）
- `smooth`、`flat`、`noperspective`（插值限定符，常用 `sm` / `eased` 替代）
- `common`、`active`、`static`、`public`、`extern`、`external`、`inline`、`noinline`、`volatile`
- `class`、`struct`、`union`、`enum`、`interface`、`namespace`、`using`、`this`、`template`、`typedef`
- `half`、`fixed`、`short`、`long`、`double`、`unsigned`、`sizeof`、`cast`、`goto`
- `packed`、`partition`、`patch`、`resource`、`subroutine`、`superp`、`asm`
- `centroid`、`invariant`、`layout`、`discard`、`precision`、`lowp`、`mediump`、`highp`

### 2.2 保留类型名（含未来扩展向量/采样器类型）

- 标量/向量/矩阵：`void`、`bool`、`int`、`uint`、`float`、`vec2/3/4`、`ivec2/3/4`、`uvec2/3/4`、`bvec2/3/4`、`dvec2/3/4`、`hvec2/3/4`、`fvec2/3/4`、`mat2/3/4`、`mat2x2`..`mat4x4`
- 采样器：`sampler1D/2D/3D/Cube`、`sampler1DShadow/2DShadow/CubeShadow`、`sampler1DArray/2DArray`、`sampler1DArrayShadow/2DArrayShadow`、`sampler2DRect`、`sampler2DRectShadow`、`samplerBuffer`、`sampler2DMS`、`sampler2DMSArray`、`sampler3DRect` 以及对应的 `isampler*`、`usampler*`、`image*`

---

## 3. 保留前缀与系统命名空间

| 前缀 / 规则 | 说明 |
|---|---|
| `gl_*` | OpenGL / GLSL 系统内置变量与常量（如 `gl_Position`、`gl_FragCoord`、`gl_VertexID`），禁止自定义声明 |
| `__*`（双下划线开头或包含 `__`） | GLSL 规范保留给编译器与预处理器内部使用 |
| `iris_*`、`mc_*`、`va*` | Iris 光影预处理注入的常见前缀，自定义着色器避免使用 |

---

## 4. Minecraft 1.21.1 Core Shader 常用系统属性 / Uniform（勿同名遮蔽）

- **顶点属性（`in`）**：`Position`、`UV0`、`UV1`、`UV2`、`Color`、`Normal`
- **常用系统 Uniform**：`ModelViewMat`、`ProjMat`、`IViewRotMat`、`ColorModulator`、`FogStart`、`FogEnd`、`FogColor`、`FogShape`、`GameTime`、`ScreenSize`、`ChunkOffset`、`Light0_Direction`、`Light1_Direction`、`Sampler0`..`Sampler7`
- **自定义 Uniform 建议**：按着色器主题加统一前缀（如 `Core*`、`Barrier*`、`Sky*`），并与对应 `*.json` 的 `uniforms` 数组逐项对齐。

---

## 5. 附：GLSL 150 打包前自检项

1. **避免 `pow(x, y)` 底数为负**：`x < 0` 在严格驱动下结果为未定义 / `NaN`；平方直接写 `d * d`，非整数次幂先 `max(0.0, x)`。
2. **避免 `int` 与 `float` 隐式混算**：浮点常量一律带小数点（`0.0`、`1.0`、`2.0`）。
3. **打包前扫一次内置名冲突**：
   ```powershell
   Get-ChildItem src\main\resources\assets\lensouls\shaders -Recurse -Include *.fsh,*.vsh |
     Select-String -Pattern "\b(noise[1-4]|sample|filter|input|output|smooth|half|fixed)\s*[\(\s=;]"
   ```
