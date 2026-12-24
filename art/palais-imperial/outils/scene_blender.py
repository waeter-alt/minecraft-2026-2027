"""blender -b --python scene_blender.py -- travaux.json   (Cycles GPU). Chaque scène : maillages + liste de vues."""
import bpy, json, sys, math, os, time
import numpy as np
from mathutils import Vector
J = json.load(open(sys.argv[sys.argv.index('--') + 1], encoding='utf8'))


def vec(p): return Vector((p[0], -p[2], p[1]))


def materiau(png, brume, horizon):
    m = bpy.data.materials.new('blocs'); m.use_nodes = True; n = m.node_tree.nodes; l = m.node_tree.links; n.clear()
    N = lambda t, **k: [setattr(x := n.new(t), a, b) for a, b in k.items()] and x or n.new(t)
    im = n.new('ShaderNodeTexImage'); im.image = bpy.data.images.load(png); im.interpolation = 'Closest'
    at = n.new('ShaderNodeAttribute'); at.attribute_name = 'teinte'
    mul = n.new('ShaderNodeMix'); mul.data_type = 'RGBA'; mul.blend_type = 'MULTIPLY'; mul.inputs['Factor'].default_value = 1
    l.new(im.outputs['Color'], mul.inputs['A']); l.new(at.outputs['Color'], mul.inputs['B'])
    df = n.new('ShaderNodeBsdfDiffuse'); l.new(mul.outputs['Result'], df.inputs['Color'])
    em = n.new('ShaderNodeEmission'); l.new(mul.outputs['Result'], em.inputs['Color']); l.new(at.outputs['Alpha'], em.inputs['Strength'])
    add = n.new('ShaderNodeAddShader'); l.new(df.outputs[0], add.inputs[0]); l.new(em.outputs[0], add.inputs[1])
    tr = n.new('ShaderNodeBsdfTransparent'); mx = n.new('ShaderNodeMixShader')
    l.new(im.outputs['Alpha'], mx.inputs[0]); l.new(tr.outputs[0], mx.inputs[1]); l.new(add.outputs[0], mx.inputs[2])
    out = n.new('ShaderNodeOutputMaterial'); fin = mx
    if brume:
        cam = n.new('ShaderNodeCameraData'); lp = n.new('ShaderNodeLightPath'); mr = n.new('ShaderNodeMapRange')
        mr.inputs['From Min'].default_value = brume[0]; mr.inputs['From Max'].default_value = brume[1]; mr.inputs['To Max'].default_value = brume[2]
        l.new(cam.outputs['View Distance'], mr.inputs['Value'])
        p = n.new('ShaderNodeMath'); p.operation = 'MULTIPLY'; l.new(mr.outputs[0], p.inputs[0]); l.new(lp.outputs['Is Camera Ray'], p.inputs[1])
        q = n.new('ShaderNodeMath'); q.operation = 'MULTIPLY'; l.new(p.outputs[0], q.inputs[0]); l.new(im.outputs['Alpha'], q.inputs[1])
        e2 = n.new('ShaderNodeEmission'); e2.inputs[0].default_value = (*horizon, 1); m2 = n.new('ShaderNodeMixShader')
        l.new(q.outputs[0], m2.inputs[0]); l.new(mx.outputs[0], m2.inputs[1]); l.new(e2.outputs[0], m2.inputs[2]); fin = m2
    l.new(fin.outputs[0], out.inputs[0]); return m


def charge(base, mat):
    d = np.load(base + '.npz'); P, U, C = d['P'], d['U'], d['C']; nq = len(P)
    V = np.empty((nq * 4, 3), np.float32); V[:, 0] = P[..., 0].ravel(); V[:, 1] = -P[..., 2].ravel(); V[:, 2] = P[..., 1].ravel()
    me = bpy.data.meshes.new('m'); me.vertices.add(nq * 4); me.vertices.foreach_set('co', V.ravel())
    me.loops.add(nq * 4); me.loops.foreach_set('vertex_index', np.arange(nq * 4, dtype=np.int32))
    me.polygons.add(nq); me.polygons.foreach_set('loop_start', np.arange(0, nq * 4, 4, dtype=np.int32))
    uv = me.uv_layers.new(name='UV'); uv.data.foreach_set('uv', U.astype(np.float32).ravel())
    a = me.attributes.new('teinte', 'FLOAT_COLOR', 'CORNER'); a.data.foreach_set('color', np.repeat(C, 4, 0).astype(np.float32).ravel())
    me.update(calc_edges=True); me.materials.append(mat)
    o = bpy.data.objects.new('m', me); bpy.context.scene.collection.objects.link(o); return o


for S in J['scenes']:
    t0 = time.time()
    if 'attend' in S and not os.path.exists(S['attend']): continue
    bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene
    sc.render.engine = 'CYCLES'; cp = bpy.context.preferences.addons['cycles'].preferences
    cp.compute_device_type = 'OPTIX'; cp.get_devices()
    for d in cp.devices: d.use = d.type == 'OPTIX'
    sc.cycles.device = 'GPU'; sc.cycles.samples = S.get('samples', 64); sc.cycles.use_denoising = True; sc.cycles.denoiser = 'OPTIX'
    sc.cycles.max_bounces = S.get('rebonds', 4); sc.cycles.transparent_max_bounces = 24; sc.cycles.sample_clamp_indirect = 4
    sc.view_settings.view_transform = S.get('vue', 'AgX'); sc.view_settings.exposure = S.get('expo', 0)
    if S.get('look'): sc.view_settings.look = S['look']
    ciel = S.get('ciel', [[0.75, 0.84, 0.95], [0.22, 0.42, 0.80]]); w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True
    n = w.node_tree.nodes; l = w.node_tree.links; bg = n['Background']; tc = n.new('ShaderNodeTexCoord'); sp = n.new('ShaderNodeSeparateXYZ'); cr = n.new('ShaderNodeValToRGB')
    l.new(tc.outputs['Generated'], sp.inputs[0]); l.new(sp.outputs[2], cr.inputs[0]); l.new(cr.outputs[0], bg.inputs[0])
    cr.color_ramp.elements[0].color = (*ciel[0], 1); cr.color_ramp.elements[1].color = (*ciel[1], 1); cr.color_ramp.elements[1].position = 0.6
    bg.inputs[1].default_value = S.get('ciel_force', 0.9)
    if S.get('fond'):  # fond uni vu par la caméra
        b2 = n.new('ShaderNodeBackground'); b2.inputs[0].default_value = (*S['fond'], 1); lp = n.new('ShaderNodeLightPath'); mx = n.new('ShaderNodeMixShader')
        l.new(lp.outputs['Is Camera Ray'], mx.inputs[0]); l.new(bg.outputs[0], mx.inputs[1]); l.new(b2.outputs[0], mx.inputs[2]); l.new(mx.outputs[0], n['World Output'].inputs[0])
    for b in S['maillages']: charge(b, materiau(b + '.png', S.get('brume'), S.get('horizon', ciel[0])))
    if S.get('soleil', True):
        so = bpy.data.lights.new('s', 'SUN'); so.energy = S.get('soleil_force', 4.0); so.angle = 0.01; so.color = S.get('soleil_couleur', [1, 0.93, 0.82])
        o = bpy.data.objects.new('s', so); sc.collection.objects.link(o); d = vec(S.get('soleil_dir', [-0.55, -0.75, -0.5])); o.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()
    for L in S.get('lampes', []):
        p = bpy.data.lights.new('p', 'POINT'); p.energy = L[3]; p.color = L[4]; p.shadow_soft_size = L[5] if len(L) > 5 else 0.6
        o = bpy.data.objects.new('p', p); o.location = vec(L[:3]); sc.collection.objects.link(o)
    c = bpy.data.cameras.new('c'); co = bpy.data.objects.new('c', c); sc.collection.objects.link(co); sc.camera = co; c.clip_end = 3000; c.clip_start = 0.05
    for V in S['vues']:
        co.location = vec(V['de']); co.rotation_euler = (vec(V['vers']) - vec(V['de'])).to_track_quat('-Z', 'Y').to_euler()
        if 'ortho' in V: c.type = 'ORTHO'; c.ortho_scale = V['ortho']
        else: c.type = 'PERSP'; c.sensor_fit = 'VERTICAL'; c.angle_y = math.radians(V.get('fov', 60))
        c.shift_y = V.get('shift', 0)
        sc.render.resolution_x, sc.render.resolution_y = V.get('taille', [1600, 900]); sc.render.resolution_percentage = 100
        sc.render.image_settings.file_format = 'PNG'; sc.render.filepath = V['sortie']; bpy.ops.render.render(write_still=True)
    print('SCENE', S.get('nom'), round(time.time() - t0, 1), 's', flush=True)
