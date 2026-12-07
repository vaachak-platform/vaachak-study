#!/usr/bin/env python3
"""Offline browser interaction and layout smoke checks. Requires Playwright and Chromium."""
from pathlib import Path
import os
from playwright.sync_api import sync_playwright
ROOT=Path(__file__).resolve().parent

def run():
    with sync_playwright() as p:
        browser=p.chromium.launch(executable_path=os.environ.get('CHROMIUM_PATH','/usr/bin/chromium'),args=['--no-sandbox'])
        page=browser.new_page(viewport={'width':1240,'height':1400},device_scale_factor=1)
        errors=[]; remote=[]
        page.on('pageerror',lambda e:errors.append(str(e)))
        page.on('request',lambda r:remote.append(r.url) if r.url.startswith(('http:','https:')) else None)
        page.set_content((ROOT/'index.html').read_text()); page.wait_for_timeout(100)
        assert page.locator('#prev').is_disabled()
        page.locator('#next').click(); assert page.locator('#jump').inner_text()=='2 / 12'
        page.locator('#jump').click(); page.locator('#pageInput').fill('12');page.locator('#jumpForm button[type=submit]').click();assert page.locator('#next').is_disabled()
        page.locator('#jump').click(); page.locator('#pageInput').fill('13');page.locator('#jumpForm button[type=submit]').click();assert page.locator('#overlay').is_visible();page.locator('#cancel').click()
        page.locator('#back').click();assert 'Resume page 12' in page.locator('#saved').inner_text();page.locator('#open').click();assert page.locator('#jump').inner_text()=='12 / 12'
        page.locator('#focus').click();assert page.locator('#toolbar').is_hidden();page.locator('#showChrome').click();assert page.locator('#toolbar').is_visible()
        page.locator('#width').click();page.locator('#plus').click();page.wait_for_timeout(80);assert page.locator('#viewport').evaluate('(e)=>e.scrollWidth>e.clientWidth')
        page.locator('#fit').click();page.wait_for_timeout(80);assert page.locator('#viewport').evaluate('(e)=>e.scrollWidth<=e.clientWidth+1')
        for s in ['loading','error','missing']:
            page.select_option('#scenario',s);assert page.locator('#notice').is_visible();assert page.locator('#next').is_disabled()
        page.select_option('#scenario','error');page.locator('#retry').click();assert page.locator('#paper').is_visible()
        page.locator('#reset').click()
        count=0
        for layout in ['phone','eink','compact','landscape']:
            page.select_option('#layout',layout)
            for theme in ['light','dark','eink']:
                page.select_option('#theme',theme)
                for font in ['normal','large']:
                    page.select_option('#font',font);page.wait_for_timeout(60)
                    assert page.locator('#paper').evaluate('(e)=>e.clientWidth>0&&e.clientHeight>0'),(layout,theme,font)
                    assert page.locator('#device').evaluate('(e)=>e.scrollWidth<=e.clientWidth+1'),(layout,theme,font,'overflow')
                    assert page.locator('#paper').evaluate('(e)=>getComputedStyle(e).backgroundColor')=='rgb(255, 255, 255)'
                    for ident in ['prev','next','jump','fit','width','minus','plus']:
                        rect=page.locator('#'+ident).bounding_box();assert rect['height']>=48 and rect['width']>=48,(ident,layout,theme,font,rect)
                    page.locator('#focus').click();page.wait_for_timeout(30)
                    assert page.locator('#device').evaluate('(e)=>e.scrollWidth<=e.clientWidth+1'),(layout,theme,font,'focus overflow')
                    page.locator('#showChrome').click();page.wait_for_timeout(30)
                    count+=1
                    if (layout,theme,font) in [('phone','light','normal'),('phone','dark','normal'),('eink','eink','normal'),('eink','eink','large'),('landscape','eink','normal'),('compact','light','large')]:
                        page.locator('#device').screenshot(path=str(ROOT/'previews'/f'{layout}-{theme}-{font}.png'))
        page.select_option('#layout','phone');page.select_option('#font','normal');page.select_option('#theme','light')
        for state in ['details','loading','error','missing']:
            page.select_option('#scenario',state);page.wait_for_timeout(60);page.locator('#device').screenshot(path=str(ROOT/'previews'/f'phone-{state}.png'))
        page.select_option('#scenario','reader');page.locator('#jump').click();page.locator('#device').screenshot(path=str(ROOT/'previews'/'phone-jump.png'));page.locator('#cancel').click();page.locator('#focus').click();page.wait_for_timeout(60);page.locator('#device').screenshot(path=str(ROOT/'previews'/'phone-focus.png'))
        assert not errors,errors;assert not remote,remote
        print(f'PASS: {count} layout/theme/font combinations; navigation, bounds, jump, resume, zoom, focus, failures/retry; no page errors or HTTP requests.')
        browser.close()
if __name__=='__main__':run()
