from playwright.sync_api import sync_playwright
from pathlib import Path
import os
p=Path(__file__).resolve().parent/'index.html'
with sync_playwright() as w:
 b=w.chromium.launch(executable_path=os.environ.get('CHROMIUM_PATH'),args=['--no-sandbox'])
 page=b.new_page(viewport={'width':1400,'height':1500});errors=[]
 page.on('pageerror',lambda e:errors.append(str(e)))
 page.set_content(p.read_text());page.wait_for_selector('.screen-title')
 for size in ['phone','eink','compact','landscape']:
  page.select_option('#size',size)
  for theme in ['light','dark','eink']:
   page.select_option('#theme',theme)
   for name in ['Today','Library','Notes','Tutor','Practice','Settings','Workspace','Reader','Document details','Study plan','Flashcards','Exam','Review']:
    page.locator('#guide button').filter(has_text=name).first.click()
    assert page.locator('#device').inner_text().strip(), (size,theme,name)
 print('156 screen/theme/device combinations rendered')
 page.select_option('#size','phone');page.select_option('#theme','light');page.locator('#guide button').filter(has_text='Today').first.click()
 page.locator('#device').get_by_role('button',name='Continue reading').click();page.locator('#device mark').click();page.locator('#device').get_by_role('button',name='Add note').click();page.locator('#nt').fill('QA demo note');page.locator('#device').get_by_role('button',name='Save note').click();page.locator('#guide button').filter(has_text='Notes').first.click();assert 'QA demo note' in page.locator('#device').inner_text()
 page.locator('#guide button').filter(has_text='Library').first.click();page.locator('#search').fill('Calculus');assert page.locator('#books .book').count()==1;page.locator('#search').fill('')
 page.locator('#guide button').filter(has_text='Settings').first.click();page.locator('#device').get_by_role('button',name='Appearance Theme, contrast, typography').click();assert page.locator('.settingdetail').count()==1;page.locator('#device').get_by_role('button',name='All categories').click();assert page.locator('.settingdetail').count()==0
 page.locator('#guide button').filter(has_text='Tutor').first.click();page.locator('#device').get_by_role('button',name='Continue lesson').click();page.locator('#device').get_by_role('button',name='2x',exact=True).click();assert 'Correct.' in page.locator('#device').inner_text();page.locator('#device').get_by_role('button',name='Close dialog').click()
 page.locator('#guide button').filter(has_text='Flashcards').first.click();page.locator('#device').get_by_role('button',name='Reveal answer').click();page.locator('#device').get_by_role('button',name='Good',exact=True).click();assert 'card 2 of 3' in page.locator('#device').inner_text()
 page.locator('#guide button').filter(has_text='Exam').first.click();page.locator('#device').get_by_role('button',name='Instantaneous rate of change').click();page.locator('#device').get_by_role('button',name='Next question').click();page.locator('#device').get_by_role('button',name='2x',exact=True).click();page.locator('#device').get_by_role('button',name='Next question').click();page.locator('#device').get_by_role('button',name='Yes',exact=True).click();page.locator('#device').get_by_role('button',name='Submit',exact=True).click();page.locator('#device').get_by_role('button',name='Confirm submission').click();assert '3/3' in page.locator('#device').inner_text()
 page.select_option('#size','eink');page.locator('#guide button').filter(has_text='Today').first.click();page.locator('#device').get_by_role('button',name='Continue reading').click();page.locator('#device mark').click();page.locator('#guide button').filter(has_text='Tutor').first.click();print('Interaction checks: note creation, search, settings, tutor, flashcards, exam score passed');assert not errors,errors
 b.close()
