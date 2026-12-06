"""Offline browser acceptance of the design model (not Android tests)."""
from pathlib import Path
import os
from playwright.sync_api import sync_playwright, expect

ROOT = Path(__file__).resolve().parent
with sync_playwright() as p:
    browser = p.chromium.launch(executable_path=os.environ.get('CHROMIUM', '/usr/bin/chromium'), args=['--no-sandbox'])
    page = browser.new_page(viewport={'width': 1220, 'height': 1450}, device_scale_factor=1)
    errors, external = [], []
    page.on('pageerror', lambda e: errors.append(str(e)))
    page.on('request', lambda r: external.append(r.url) if r.url.startswith(('http:', 'https:')) else None)
    page.set_content((ROOT / 'index.html').read_text(encoding='utf-8'))
    device = page.locator('#device')
    expect(page.locator('#results .doc')).to_have_count(4)
    expect(page.locator('#no-results')).to_be_hidden()
    page.locator('[data-filter=EPUB]').click()
    expect(page.locator('#results .doc')).to_have_count(1)
    page.locator('#search').fill('nothingmatches')
    expect(page.locator('#empty-title')).to_have_text('No matching documents')
    page.locator('#empty-action').click()
    expect(page.locator('#results .doc')).to_have_count(4)
    page.locator('#view-toggle').click()
    expect(page.locator('#results')).to_have_class('list')
    page.locator('#sort').select_option('title')
    expect(page.locator('#results .doc-title').first).to_have_text('Calculus')
    page.locator('#results [data-doc=calc]').click()
    expect(page.locator('#content h1')).to_have_text('Document details')
    page.locator('#remove').click()
    expect(page.get_by_role('dialog')).to_be_visible()
    page.keyboard.press('Escape')
    expect(page.get_by_role('dialog')).to_have_count(0)
    page.locator('#remove').click()
    page.locator('#confirm-remove').click()
    expect(page.locator('#results .doc')).to_have_count(3)
    page.locator('#import').click()
    page.locator('[data-import=duplicate]').click()
    expect(page.locator('#results .doc')).to_have_count(4)
    page.locator('#import').click()
    page.locator('[data-import=duplicate]').click()
    expect(page.locator('.notice strong')).to_have_text('Already in your library')
    expect(page.locator('#results .doc')).to_have_count(4)
    page.locator('#import').click()
    page.locator('[data-import=invalid]').click()
    expect(page.locator('.notice strong')).to_have_text('Import failed')
    expect(page.locator('#results .doc')).to_have_count(4)
    page.locator('#profile').click()
    page.locator('[data-profile=Research]').click()
    expect(page.locator('#empty-title')).to_have_text('Your library is empty')
    page.locator('#empty-action').click()
    page.locator('[data-import=new]').click()
    expect(page.locator('#results .doc')).to_have_count(1)
    page.locator('#profile').click()
    page.locator('[data-profile=Personal]').click()
    expect(page.locator('#results .doc')).to_have_count(4)
    expect(page.locator('[data-doc=physics]')).to_have_count(0)
    print('PASS: filter, search, list, sort, details, removal, duplicate, invalid import, profile-local demo state')
    shots=ROOT/'previews'; shots.mkdir(exist_ok=True)
    for size,theme,scenario,filename in [
        ('eink','eink','populated','eink-library.png'),('phone','light','populated','phone-library.png'),
        ('phone','dark','populated','phone-library-dark.png'),('eink','eink','empty','eink-empty.png'),
        ('phone','light','import','phone-import.png'),('eink','eink','details','eink-details.png'),
        ('phone','light','duplicate','phone-duplicate.png'),('phone','dark','remove','phone-remove.png'),
        ('phone','light','error','phone-error.png'),('phone','light','empty','phone-empty.png')]:
        page.locator('#device-size').select_option(size);page.locator('#theme').select_option(theme);page.locator('#scenario').select_option(scenario)
        device.screenshot(path=str(shots/filename), animations='disabled')
    page.locator('#scenario').select_option('populated')
    for size in ['eink','phone','compact','landscape']:
        page.locator('#device-size').select_option(size)
        for font in ['normal','large','extra']:
            page.locator('#font').select_option(font)
            # No horizontal overflow in main scrolling pane or nav.
            overflow=page.locator('#content').evaluate('(x)=>x.scrollWidth-x.clientWidth')
            assert overflow <= 1, (size,font,overflow)
            assert page.locator('#import').is_visible()
    page.locator('#device-size').select_option('eink');page.locator('#font').select_option('large');page.locator('#theme').select_option('eink')
    device.screenshot(path=str(shots/'eink-large-font.png'), animations='disabled')
    assert not errors,errors
    assert not external,external
    print('PASS: 12 size/font combinations, 11 preview captures, no JavaScript errors or external requests')
    browser.close()
