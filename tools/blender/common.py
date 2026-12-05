"""Shared helpers for the Blender asset pipeline (run inside Blender's Python).

Coordinates: helpers take game/glTF-style positions (x right, y up, z towards the camera)
and convert to Blender's Z-up space: (x, y, z)_gltf -> (x, -z, y)_blender.
"""
import math
import os

import bpy
from mathutils import Vector

SRC = os.environ.get("AOS_ASSETS_SRC", r"C:\Users\maria\Tools\assets-src")

PACKS = {
    "td": os.path.join(SRC, "tower-defense-kit", "Models", "GLB format"),
    "castle": os.path.join(SRC, "castle-kit", "Models", "GLB format"),
    "town": os.path.join(SRC, "fantasy-town-kit", "Models", "GLB format"),
    "chars": os.path.join(SRC, "mini-characters", "Models", "GLB format"),
    "nature": os.path.join(SRC, "nature-kit", "Models", "GLTF format"),
}


def reset():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def gl(x, y, z):
    """glTF/game coordinates -> Blender coordinates."""
    return Vector((x, -z, y))


def imp(pack, name, at=(0.0, 0.0, 0.0), rot_y=0.0, scale=1.0):
    """Imports a model and returns its top-level objects, placed at a glTF-space position.

    rot_y is a rotation (degrees) around the vertical axis.
    """
    path = os.path.join(PACKS[pack], name + ".glb")
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=path)
    new = [o for o in bpy.data.objects if o not in before]
    roots = [o for o in new if o.parent is None or o.parent not in new]
    for r in roots:
        r.location = gl(*at)
        r.rotation_mode = 'XYZ'
        r.rotation_euler = (0.0, 0.0, math.radians(rot_y))
        r.scale = (scale, scale, scale)
    bpy.context.view_layer.update()
    return new


def meshes(objs=None):
    objs = objs if objs is not None else bpy.data.objects
    return [o for o in objs if o.type == 'MESH']


def join_static(name):
    """Applies transforms and joins every mesh in the scene into one object (one draw call)."""
    ms = meshes()
    bpy.ops.object.select_all(action='DESELECT')
    for o in ms:
        o.select_set(True)
    bpy.context.view_layer.objects.active = ms[0]
    # Unparent while keeping world transforms, then apply them.
    bpy.ops.object.parent_clear(type='CLEAR_KEEP_TRANSFORM')
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
    bpy.ops.object.join()
    obj = bpy.context.view_layer.objects.active
    obj.name = name
    # Remove leftover empties.
    for o in list(bpy.data.objects):
        if o.type == 'EMPTY':
            bpy.data.objects.remove(o, do_unlink=True)
    return obj


OUTLINE_COLOR = (0.016, 0.011, 0.008, 1.0)


def outline_material():
    """Near-black, rough, single-sided ink for inverted-hull outlines (doubleSided=false).
    Deliberately lit, not KHR_materials_unlit: gltfio's unlit material borrows Filament's default material for the
    skinned depth pass, which exceeds 256 vertex uniform vectors and fails to link on some GPUs (the emulator).
    The game recognises it by name and never tints it."""
    mat = bpy.data.materials.get("Outline")
    if mat is not None:
        return mat
    mat = bpy.data.materials.new("Outline")
    mat.use_nodes = True
    mat.use_backface_culling = True
    bsdf = mat.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = OUTLINE_COLOR
    bsdf.inputs["Roughness"].default_value = 1.0
    bsdf.inputs["Metallic"].default_value = 0.0
    return mat


def add_outline(obj, thickness):
    """Cartoon outline: appends a copy of the mesh pushed out along smoothed normals, with reversed winding and
    the Outline material. Back-face culling hides it except for the rim peeking past the silhouette.
    Vertex groups are kept, so skinned characters bend their outline with them."""
    import bmesh
    me = obj.data
    mat = outline_material()
    me.materials.append(mat)
    idx = len(me.materials) - 1
    bm = bmesh.new()
    bm.from_mesh(me)
    bm.normal_update()

    def key(co):
        return (round(co.x, 4), round(co.y, 4), round(co.z, 4))

    faces = list(bm.faces)
    ret = bmesh.ops.duplicate(bm, geom=list(bm.verts) + list(bm.edges) + faces)
    new_faces = [g for g in ret["geom"] if isinstance(g, bmesh.types.BMFace)]
    new_verts = [g for g in ret["geom"] if isinstance(g, bmesh.types.BMVert)]
    # Imported glTF meshes are split at every hard edge: weld the copy so it is one closed surface, then orient it
    # outward (the source winding isn't trusted: Kenney materials are double-sided).
    bmesh.ops.remove_doubles(bm, verts=new_verts, dist=1e-4)
    new_faces = [f for f in new_faces if f.is_valid]
    new_verts = list({v for f in new_faces for v in f.verts})
    bmesh.ops.recalc_face_normals(bm, faces=new_faces)
    bm.normal_update()
    # Average face normals per position so split (hard-edged) vertices move together and the shell has no cracks.
    acc = {}
    for f in new_faces:
        n = f.normal * max(f.calc_area(), 1e-6) ** 0.5
        for v in f.verts:
            k = key(v.co)
            acc[k] = acc.get(k, Vector((0.0, 0.0, 0.0))) + n
    for v in new_verts:
        n = acc.get(key(v.co))
        if n is None or n.length < 1e-6:
            continue
        v.co += n.normalized() * thickness
    bmesh.ops.reverse_faces(bm, faces=new_faces)
    for f in new_faces:
        f.material_index = idx
        f.smooth = True
    bm.to_mesh(me)
    bm.free()
    me.update()


def bounds(objs=None):
    bpy.context.view_layer.update()
    dg = bpy.context.evaluated_depsgraph_get()
    lo = Vector((1e9, 1e9, 1e9))
    hi = Vector((-1e9, -1e9, -1e9))
    for o in meshes(objs):
        ev = o.evaluated_get(dg)
        mesh = ev.to_mesh()
        for v in mesh.vertices:
            w = ev.matrix_world @ v.co
            lo = Vector(map(min, lo, w))
            hi = Vector(map(max, hi, w))
        ev.to_mesh_clear()
    return lo, hi


def export_glb(path, animations=False):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    bpy.ops.export_scene.gltf(
        filepath=path,
        export_format='GLB',
        export_yup=True,
        export_apply=True,
        export_texcoords=True,
        export_normals=True,
        export_materials='EXPORT',
        export_cameras=False,
        export_lights=False,
        export_skins=animations,
        export_animations=animations,
        export_morph=False,
    )


def setup_render(res=512, transparent=True):
    scene = bpy.context.scene
    engines = [e.identifier for e in bpy.types.RenderSettings.bl_rna.properties['engine'].enum_items]
    scene.render.engine = 'BLENDER_EEVEE' if 'BLENDER_EEVEE' in engines else engines[0]
    scene.render.resolution_x = res
    scene.render.resolution_y = res
    scene.render.film_transparent = transparent
    scene.render.image_settings.file_format = 'PNG'
    scene.render.image_settings.color_mode = 'RGBA'
    scene.view_settings.view_transform = 'Standard'
    world = bpy.data.worlds.new("World") if not bpy.data.worlds else bpy.data.worlds[0]
    scene.world = world
    world.use_nodes = True
    bg = world.node_tree.nodes.get("Background")
    if bg:
        bg.inputs[0].default_value = (0.9, 0.93, 1.0, 1.0)
        bg.inputs[1].default_value = 0.9
    sun_data = bpy.data.lights.new("Sun", 'SUN')
    sun_data.energy = 3.2
    sun = bpy.data.objects.new("Sun", sun_data)
    sun.rotation_euler = (math.radians(50), math.radians(10), math.radians(35))
    scene.collection.objects.link(sun)


def frame_camera(objs=None, margin=1.15, yaw=45.0, pitch=35.0, box=None):
    """Orthographic 3/4 camera framing the given objects (or an explicit (center, size) box)."""
    if box is not None:
        center, size = Vector(box[0]), box[1]
    else:
        lo, hi = bounds(objs)
        center = (lo + hi) / 2
        size = max((hi - lo).length, 0.01)
    cam_data = bpy.data.cameras.new("Cam")
    cam_data.type = 'ORTHO'
    cam_data.ortho_scale = size * margin
    cam = bpy.data.objects.new("Cam", cam_data)
    bpy.context.scene.collection.objects.link(cam)
    yaw_r = math.radians(yaw)
    pitch_r = math.radians(pitch)
    d = size * 3
    cam.location = center + Vector((math.sin(yaw_r) * math.cos(pitch_r) * d, -math.cos(yaw_r) * math.cos(pitch_r) * d, math.sin(pitch_r) * d))
    direction = center - cam.location
    cam.rotation_euler = direction.to_track_quat('-Z', 'Y').to_euler()
    bpy.context.scene.camera = cam
    return cam


def render(path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    bpy.context.scene.render.filepath = path
    bpy.ops.render.render(write_still=True)
