"""Build a temporary rendering of legacy Acrobat signature status layers."""
from io import BytesIO

from pyhanko.pdf_utils import generic as g
from pyhanko.pdf_utils.incremental_writer import IncrementalPdfFileWriter
from pyhanko.pdf_utils.reader import PdfFileReader


# Coordinates in a 100-unit square, with the origin at the bottom left.
TICK = ((12, 41), (21, 53), (41, 31), (75, 89), (88, 81), (40, 13))
TICK_GREEN = (0, 191, 0)
SHADOW = (2.5, -4)


def tick_commands(x, y, size):
    scale = size / 100
    path = ' '.join(f'{a} {b} {"l" if i else "m"}' for i, (a, b) in enumerate(TICK))
    green = TICK_GREEN[1] / 255
    return (f'q {scale:f} 0 0 {scale:f} {x:f} {y:f} cm '
            f'q 1 0 0 1 {SHADOW[0]} {SHADOW[1]} cm 0 g {path} h f Q '
            f'0 {green:.8f} 0 rg 0 G 1 w 0 j {path} h B Q')


def replace_children(writer, form, replacements):
    # Clone the resources so a shared appearance on another field is unaffected.
    resources = g.DictionaryObject(form['/Resources'])
    objects = g.DictionaryObject(resources['/XObject'])
    for key, value in replacements.items():
        objects[g.pdf_name(key)] = writer.add_object(value)
    resources[g.pdf_name('/XObject')] = objects
    return form_stream(form, form.data, resources)


def form_stream(form, commands, resources):
    result = g.StreamObject(stream_data=commands)
    for key in ('/Type', '/Subtype', '/BBox', '/Matrix', '/FormType'):
        if key in form:
            result[g.pdf_name(key)] = form[key]
    result[g.pdf_name('/Resources')] = resources
    return result


def status_layer(form, tick):
    a, b, c, d = map(float, form['/BBox'])
    x, y, w, h = min(a, c), min(b, d), abs(c-a), abs(d-b)
    if min(w, h) <= 0:
        raise ValueError('Empty layer')
    resources = g.DictionaryObject()
    if tick:
        size = min(w, h)
        commands = tick_commands(x+(w-size)/2, y+(h-size)/2, size)
    else:
        resources[g.pdf_name('/Font')] = g.DictionaryObject({
            g.pdf_name('/F'): g.DictionaryObject({
                g.pdf_name('/Type'): g.pdf_name('/Font'),
                g.pdf_name('/Subtype'): g.pdf_name('/Type1'),
                g.pdf_name('/BaseFont'): g.pdf_name('/Helvetica')})})
        size = min(w*.146, h*.79)
        commands = (f'q 0 g BT /F {size:f} Tf {x+w*.006:f} {y+h-size:f} Td '
                    '(Signature valid) Tj ET Q')
    return form_stream(form, commands.encode('ascii'), resources)


def preview_bytes(original, password):
    """Called only after successful validation. Never save these bytes as a signed PDF."""
    source = BytesIO(original)
    reader = PdfFileReader(source)
    if reader.encrypted:
        reader.decrypt(password or '')
    field = reader.embedded_regular_signatures[-1].sig_field
    if '/Kids' in field:
        if len(field['/Kids']) != 1:
            return None
        field = field['/Kids'][0].get_object()
    if '/AP' not in field:
        return None
    appearance = field['/AP']['/N']
    objects = appearance['/Resources']['/XObject']
    frame = objects['/FRM'] if '/FRM' in objects else appearance
    layers = frame['/Resources']['/XObject']
    if not all(name in layers for name in ('/n1', '/n2', '/n4')):
        return None
    writer = IncrementalPdfFileWriter(source, prev=reader)
    updated = replace_children(writer, frame, {
        '/n1': status_layer(layers['/n1'], True),
        '/n4': status_layer(layers['/n4'], False),
    })
    if frame is not appearance:
        updated = replace_children(writer, appearance, {'/FRM': updated})
    field[g.pdf_name('/AP')] = g.DictionaryObject({g.pdf_name('/N'): writer.add_object(updated)})
    writer.update_container(field)
    output = BytesIO()
    writer.write(output)
    return output.getvalue()
