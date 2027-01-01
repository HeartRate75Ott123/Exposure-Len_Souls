# 铁序双守卫 · E 版正面修订

**推荐 [E5 · 方手直脚、衰减槽](E5-方手直脚衰减槽.png)**。以用户选中的 [E](E-铁序叠甲.png) 为底。只到正面选型，尚无实模、UV 或动画验收。

![E5](E5-方手直脚衰减槽.png)

| 位置 | 后续三视图与建模约束 |
|---|---|
| 手与脚 | 每只手一块，握剑用挂点。取消指节、拇指、鞋尖和脚跟。胫甲直落至地，底边一格压暗，沿用膝肘弯曲要求。侧面同样不伸出脚掌。 |
| 炮手左肩 | 盾面用折脊、暗蓝铁板和厚银边表现重量。军徽用旧金属压印，右下缺口才露源质。纹样和缺口跟盾走，不拆活动件。 |
| 源质虚影 | 破盔、盾角、剑士右臂用深镜芯、灰蓝转面与整格冰白高光。放弃前轮细线。 |
| 剑士长剑 | 保留[剑尖参考](补充参考/06.png)及[全图](前轮/B-红兜帽.png)的钢刃收口。暗槽提前截断，横向封钢，再对称斜收成短平端。辐射绿从护手向下逐级压暗，末段留黑。建议联动蓄力时才让亮区向前推进，发光不越过钢封口。 |

**尺寸复核**　1536 × 1024 原图，破盔、上臂、前臂与盾角亮面在 y=138、292、386、529 分别约 22、21、18、24 图像像素宽。剑槽亮段约 26–28，左右钢边各约 16–17。原先的半格细折线已去掉，仍有宽度差异。正面按剑刃约 60 像素宽折算，做贴图时按钢、槽、钢各一格绘制，深浅沿长度整格换色，不能照抄图中半格阴影。盾上的斜边和剑尖用几何收形。真正的 16 像素/格密度需在模型六面 UV 上复查。

[分段剑槽对照 E4](E4-方手直脚分段槽.png) · [早期色块 E3](E3-双守卫正面修订.png) · [E2](过程/E2-色块试验.png) · [E1](过程/E1-实心剑尖.png)

新增参考 [01](补充参考/01.png)、[02](补充参考/02.png) 看关节和腰部间隙，[03](补充参考/03.png)、[04](补充参考/04.png) 看转面与叠肩，[05](补充参考/05.png) 看金属明暗。仅供内部审图，不进游戏资源。

## 内置 imagegen 记录

### 过程/E1-实心剑尖

1. E-铁序叠甲.png
2. 补充参考/06.png
3. 前轮/B-红兜帽.png（与图 7 哈希相同）
4. 补充参考/03.png
5. 补充参考/04.png

```text
LOCAL EDIT ONLY to the first image, our approved E artwork of two navy blue armored knights. Output the identical full original 1536x1024 sheet, same full bodies, feet and margins. The single thing to fix is the sword tip at lower center-right (x 1013, y 939-994). Use the second image, the little reference crop of a steel sword tip, as the exact desired shape at that location. The third image is only to see how that sword end looks at full size. Do NOT adopt the costumes, colors, proportions or other elements from the third image. 
The existing blade ends as two prongs with a black split. Fill the bottom of the blade with solid silver-gray metal. End the dark central fuller with a straight horizontal cutoff high above the tip, bridge the two parallel steel bevels with a FULL-WIDTH solid steel bar, then two SHORT diagonal cuts, symmetrical taper down to a small FLAT horizontal end, like the short blunt chisel point on image 2. Tip height about 0.55 blade width. Clear center ridge dividing two subtly different flat steel planes. Absolutely no fork, hole, open gap, V notch or dark slit through the tip. Keep the thin jagged lime green energy line exactly as in image 1 ending well BEFORE that solid tip. The rest of both figures, gun, gold sword guard, cloak, eyes, background, angular pixel texture detail, colors and shapes should remain untouched. Images 4 and 5 are visual context for the hard hand-built armor style only, no additions. No text.
```

### 过程/E2-色块试验

1. 过程/E1-实心剑尖.png
2. 补充参考/03.png
3. 补充参考/02.png

```text
Precisely correct the texture pixel consistency of THIS original Blockbench front-view concept. Keep image 1 exactly, 1536x1024, same arrangement, scale, poses, full silhouettes including solid short silver chisel-point to sword. No redesign. ONLY change these local textures that are drawn too thin for the pixel grid:
1) The centered green zigzag on the sword is a mistake. ERASE it and the fine dark groove completely. The entire long straight blade is precisely THREE EQUAL WIDTH COLUMNS: left silver, center muted acid yellow-green, right silver, with NO extra lines in between. The green stripe is now ONE WHOLE PIXEL COLUMN wide (20 screen pixels, the same width as one silver edge). Make this stripe straight, perfectly centered, continuous, no bends or lightning or line art. Use flat moss-green square pixels, with clusters of 2 brighter lime squares to suggest fuel. Finish the green well above the unchanged solid steel tip. Square horizontal color cutoff. 
2) Erase ALL of the thin light blue outlined cracks and fine paths on the big guard's cheek, the shield on the big guard and the skinny guard's whole crystalline sword arm. Replace with discrete staggered chunky SQUARE CLUSTERS of foggy steel blue and a few icy pale blue SQUARES painted on the dark glass planes. Each single square is the SIZE OF THE LARGE SQUARE RIVET on shield, the same width as a gold hanging epaulet stripe, around 20 screen pixels. Big patches of dark glass, one or two pale-blue square glints per plane and a medium blue plane. Like the coarse 16x16 pixels in reference 2 and 3. ABSOLUTELY NO thin glint lines, no skinny electric cracks, no thin blue borders, no highlights outlining the geometry. Keep the angular outer shapes. No change to the cannon, armor, clothing or their colors. Preserve crisp straight cut edges of the rotated boxes. No extra elements or text.
```

### E3-双守卫正面修订

1. 过程/E2-色块试验.png
2. 过程/E1-实心剑尖.png
3. 实例 background6.png
4. 补充参考/03.png

```text
Edit image 1 only. Retain near-identical composition, positions, the full 1536x1024 front portrait of both figures, same sword and its solid silver closed chisel end, with no other design changes. Fix material paint on the dark glass corruption of the heavy knight's shield and cheek and thin knight's right arm. Restore the angular overlapping fractured silhouette of the sword arm and cheek shard as in image 2 but absolutely NO spider cracks, thin bright edges, lightning or hairline marks, and never bring back the jagged sword stripe. Image 3 for smoked dark glass colors ONLY. Image 4 for rendering technique. 
Specifically connect the lonely blue squares on the shield into ONE oblique slash of smoked mirror crossing it, made out of a contiguous staircase of overlapping LARGE 20x20 pixel square texture patches. Dark center with clustered desaturated blue-grey square pixels and one ice-cyan square glint. The sword arm needs to look fractured and crystalline as in image 2: angular slanted cuboids with dark mirror faces, one medium-blue broad face and a full square of light blue on each exposed corner, on a consistent coarse texture grid. On the gunner helmet one angular smoky protrusion. NO outlining the edges at all, no loose dots. 
Blade keeps the exact three equal columns of silver | dark olive green | silver from image 1, but have just a single brighter lime segment two squares high near the crossguard and much darker olive below, not dotted. Absolutely keep the full-width horizontal silver bridge and short solid flat-ended silver tip. DO NOT change the rest of image 1, armor, hands or feet, costumes, proportions, materials or background. No text.
```

### E4-方手直脚分段槽

1. E3-双守卫正面修订.png
2. docs/底片先生/人模重制/卷发版等尺.png
3. docs/底片先生/人模重制/参考/07.png
4. 补充参考/06.png

```text
Edit IMAGE 1, our accepted E design. Keep the EXACT lineup of both original Minecraft 16px Blockbench knights from flat front, planted, whole bodies, 1536x1024, dark background. Same heights, widths, poses, blue high collar, epaulets, shoulder cloth, head, belt, visible legs, elbow crystals, scale, artillery and grip. Change ONLY the following model details. IMPORTANT animation-friendly cuboid simplicity. Image 2 shows how the hands and feet MUST be built. 
HANDS: All three visible hands must each be a SINGLE solid blackened navy rectangular mitten BOX with just one plain flat front face. Completely delete fingers, thumb, individual knuckles, stripes, grooves, seams and finger highlights. Sword passes through the solid block fist at the current grip. 
LEGS: remove the entire boot geometry below each shin from BOTH characters. Continue the same greave as a straight rectangular prism all the way down to the ground, generous sturdy straight columns same width from just below knee to floor, underside a level square cutoff. No boot, no shoe, no projecting toe, no wider ankle, no heel, no foot pieces, no projecting trim at ankle. Just a darker last row of pixels on the same flat straight shin. Use image 2's straight legs and feet.
SHIELD: replace the shiny spotted blue panel on the fat guard's left shoulder (viewer right) with a sturdy heraldic battered iron heater shield of the SAME size, angle and plain rim. Solid folded gunmetal with one off-center raised ridge dividing two broad planes, dark desaturated navy painted steel, muted silver lit lip, dark underside. One worn dull antique gold three-pronged gate insignia of 5 square pixels across in center. Only the bottom outer corner torn away by a bite of smoky grey-blue crystal, tiny patch of chipped pale blue at that break. No dots, no striped reflections, no lines of lightning. Anchor craftsmanship to the plate construction of image 3.
SWORD: preserve its position, width, bronze hilt, parallel silver edges, same solid short closed trapezoid tip. Central recessed fuller a deep near-black blue steel like image 4. REPLACE the dull olive solid stripe by a segmented radioactive inlay. Three chunks of luminous acid yellow-green crystal recessed in the black groove near the hilt, top half and lower middle, separated by generous dark metal gaps, one entire large square pixel column wide. Each chunk has a bright lime cap and darker green base, descending in length 4, 3, 2 pixels. No fine lines, not little dots, no long neon stripe, no leaf-green paint. Leave the last fifth dark before the solid tip. 
Match image 1 exactly on everything else. Whole coarse square texels on the planes, angled crisp edges from rotated boxes only. No text.
```

### E5-方手直脚衰减槽

1. E4-方手直脚分段槽.png
2. docs/底片先生/人模重制/参考/07.png

```text
Very localized edit of image 1, original front lineup of the Iron Order. Keep the exact whole frame full characters head to feet, same design, same spacing, same 1536x1024. Keep EXACTLY the solid simple featureless single BOX hands with ZERO fingers on both knights and the absolutely straight square shins cut flush at ground, NO shoes. Keep the iron shield shape and center ridge. Only adjust these material details:
A) Replace the three artificial evenly spaced green dashes inside the sword's narrow center groove with a single continuous area of ancient irradiated corrosion which dies away in the dark. Preserve the SAME single full-texel-width groove, exactly the width of each silver side rail. One faceted chartreuse cluster just under the crossguard (small muted lime, 2 bright near-yellow pixels, moss lime); below it a continuous run of moss-green, dark forest green and nearly black green chunks each 2 to 4 squares high that disappears fully into blue-black at two thirds down. KEEP final third of fuller completely dark. No gradients, very coarse stepped palette, same wide square texels. NO bright stripe the full length, NO separated lights or bars or dots, no skinny lightning. Solid short symmetrical chisel tip unchanged.
B) On the shield, replace that bright gold three-tooth symbol with a muted embossed worn warm pewter gatehouse emblem like an angular portcullis, a broad central upstroke and two stepped crenellations cut from large square pixels. Set into the dark blue iron of the ridged surface. One full pixel edge catching light on the upper left of the shield, dark undercut inside rim, large clusters of cold grey pixels on the shaded right plane. Make the lower broken edge a single bold notch with just ONE angular exposed icy blue-grey crystal face. Actual coarse 16x16 texture style as image 2. Don't add decorations elsewhere. Keep the same dark solid background, all existing costumes and face masks, helmet and arm crystal and cannon. No caption.
```

