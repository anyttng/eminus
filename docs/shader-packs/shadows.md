# Shadows

Part of the [Eminus shader-pack contract](../shader-pack-contract.md).

`eminus_shadow.glsl` runs for the LOD's opaque and cutout faces in your shadow pass, and `eminus_shadow_translucent.glsl` for its translucent ones, with `fragment.translucent` set. Without either file, your own shadow program runs for those faces ([Your own shadow program](#your-own-shadow-program)). `eminus_shadow.glsl` never receives a translucent fragment.

Both files' `fragment` carries the same fields as in the other two programs ([The fragment function](fragment.md)), with `viewPos` and `normal` in the shadow view's space. Where your `shadow` program reads its texture at a fixed mip level, read it through `eminus_colorLod` ([The texture at a chosen level](fragment.md#the-texture-at-a-chosen-level)). The body of your `shadow` fragment code moves over the way your terrain code did. `gl_ProjectionMatrix` and `gl_ModelViewMatrix` are the shadow pass's own, and everything Iris hands your `shadow` program is available.

`shadowtex1` holds the opaque casters alone, near and LOD alike, and `shadowtex0` the translucent ones in front of them.

Both shadow files take the same vertex hook. Your shadow sampling reads the map through your distortion, so the LOD has to be written through it too. Where `vertex.shadow` is `true`, `eminus_vertexPosition` returns `eminus_project(vertex.playerPos)` with the distortion your `shadow` vertex program applies to its own clip position ([The vertex hook](vertex-hook.md)). A pack whose shadow map is not distorted returns the projected position as it is.

The LOD reaches your shadow map only as far as your `shadowDistance` does. Iris's shadow map is a square of that half-width around the camera, so a pack whose shadow distance stays inside the render distance shows no LOD shadow at all.

## Shadow planes

The shadow map's depth runs between `shadowNearPlane` and `shadowFarPlane` along the light, and Iris's defaults, `-100.05` and `156.0` blocks, cut away the LOD past them under a low sun. Set both to `-1.0`, as a pack does for Distant Horizons:

```glsl
const float shadowNearPlane = -1.0;
const float shadowFarPlane = -1.0;
```

## Your own shadow program

Without `eminus_shadow.glsl`, Eminus draws the LOD's opaque and cutout faces through the program Iris would use for cutout terrain in your shadow pass, which is `shadow_cutout`, or `shadow` where the pack has no `shadow_cutout`. Without `eminus_shadow_translucent.glsl`, the translucent faces go through `shadow_water`, or `shadow` where the pack has no `shadow_water`. Both stages are yours, so your distortion, your alpha test and whatever you write to `shadowcolor0` apply to the LOD as they do to near terrain.

Your vertex stage runs here, not `eminus_vertex.glsl`. Its `mc_Entity.x` carries the real block id at every `level` and with LOD Animations off. The limits of [The vertex hook](vertex-hook.md) do not apply to it.

Eminus fills the inputs your vertex stage reads from each LOD vertex:

| Input | Value |
| --- | --- |
| `gl_Vertex`, `gl_Normal` | The LOD vertex and its face's normal. |
| `gl_MultiTexCoord0` | Coordinates in voxels across the face, so `fract` of them is the place within one voxel. A voxel is one block at `level` 0 and `2^level` blocks past it. Keep them in the varying your fragment stage samples with. |
| `gl_MultiTexCoord1`, `gl_MultiTexCoord2` | The LOD's block and sky light in the game's units, `0` to `240`, as for terrain. |
| `gl_TextureMatrix[0]`, `gl_TextureMatrix[1]` | In both stages, the identity and the game's lightmap matrix that takes those units to the lightmap's texel centers. |
| `gl_Color` | White. The biome tint is already in the texture color below. |
| `mc_Entity` | The block's id from `block.properties` in `x`, the other components `0`. |
| `mc_midTexCoord`, `at_midBlock`, `at_tangent` | `0`. |

Where your fragment stage samples its texture (`gtexture`, `tex`, `texture` or `gcolor`), Eminus replaces the lookup with one into the LOD's own textures, tinted and repeated block by block, at the coordinates you pass. This holds for `texture`, `texture2D`, `textureLod`, `texture2DLod`, `textureGrad`, `texture2DGrad` and `texture2DGradARB`.

Eminus does not run a program, and the faces it would draw cast no shadow, when it:

- samples that texture in its vertex stage, or names it anywhere other than in its `uniform` declaration and as the first argument of one of the lookups above (passed into a function of your own, `textureSize`, `texelFetch`)
- declares one of the inputs above together with another name in one declaration
- declares `mc_Entity` as a type other than `int`, `uint`, `float` or one of their vectors
- has no `main`, or more than one
- carries a geometry or tessellation stage

The game log then carries one line naming the program and the reason. Ship the contract file for those faces in such a pack.

## When the shadows are drawn

- **Shadow:** inside your shadow pass, after the near field's opaque terrain, into `shadowcolor0`, `shadowcolor1` and `shadowtex0` in the flip state your `shadow` program sees.
- **Translucent shadow:** inside your shadow pass, after Iris copies the opaque shadow depth into `shadowtex1`, beside the near field's translucent terrain, into `shadowcolor0`, `shadowcolor1` and `shadowtex0`. Only while your pack draws translucent terrain into its shadow map, that is while `shadowTranslucent` in `shaders.properties` is not `false`.

## The LOD shadow map

In your `deferred` lighting, read the shadow of a pixel only the LOD drew from `eminus_lodShadow` in place of your own shadow map. Eminus draws the map only for a pack whose programs name `eminus_lodShadow` or a name beginning with `eminusLodShadow`.

```glsl
float eminus_lodShadow(vec3 scenePos);
```

Pass the position relative to the camera, as `gbufferModelViewInverse` gives it, with the bias your own lookup adds already applied. It returns `1.0` where the point is lit and `0.0` where a LOD face shades it, read from one texel with no filtering and no bias of its own. It returns `1.0` outside the map and on a frame with no map. Call it in any program that runs after your shadow pass, `shadowcomp` included, and Eminus supplies it there. In your `shadow` programs it returns `1.0`.

| Name | Type | Meaning |
| --- | --- | --- |
| `eminusLodShadowTex` | `sampler2D` | The LOD's depth seen from the light, read as `shadowtex0` reads. Read it with `texelFetch`. |
| `eminusLodShadowModelView` | `mat4` | Takes a position relative to the camera into the map's view. |
| `eminusLodShadowProjection` | `mat4` | Takes that view into the map's clip space, as `shadowProjection` does for your map. |
| `eminusLodShadowDistance` | `int` | Half the map's width in blocks, `0` on a frame with no map. |

To filter the map your own way, read these names in place of `shadowtex0`, `shadowModelView` and `shadowProjection`, and test `eminusLodShadowDistance` first. The map holds the LOD's opaque and cutout faces alone. Read translucent casters from your own `shadowtex0`, for the shadow's color and for any depth your blocker search takes.

The map covers the square your shadow map covers, at its resolution. A pack whose `shadowFov` makes its shadow projection perspective gets no map.

Do not declare a name that begins with `eminus_lodShadow`.
