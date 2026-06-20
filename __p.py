import urllib.request, re

for port in [80, 8080]:
    try:
        resp = urllib.request.urlopen(f'http://127.0.0.1:{port}/employee/files', timeout=5)
        body = resp.read().decode('utf-8')
        print(f'Port {port}: HTTP {resp.status}, len={len(body)}')
        fns = re.findall(r'function\s+(\w+)', body)
        print(f'  Functions: {len(fns)} total')
        has_huc = 'function handleUploadClick()' in body
        has_drag = 'function initUploadDragDrop()' in body
        print(f'  has handleUploadClick: {has_huc}')
        print(f'  has initUploadDragDrop: {has_drag}')
        if not has_huc:
            print(f'  First 100 chars near handleUploadClick:')
            idx = body.find('handleUploadClick')
            if idx >= 0:
                print(f'    {repr(body[max(0,idx-50):idx+100])}')
    except Exception as e:
        print(f'Port {port}: Error - {e}')
    print()
