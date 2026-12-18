from playwright.sync_api import sync_playwright
from pathlib import Path
import urllib.request as req, urllib.error, json, collections
url='http://localhost:3000'
tracks=json.load(req.urlopen(url+'/api/tracks'))
assert len(tracks)==100 and min(t['seconds'] for t in tracks)>60
assert sorted(collections.Counter(t['genre'] for t in tracks).values())==[20]*5
for t in tracks:
    for resource in ['/audio/%03d.mp3'%t['id'],'/img/%d.webp'%t['id']]:
        with req.urlopen(req.Request(url+resource,method='HEAD')) as response:
            assert int(response.headers['Content-Length'])==Path(resource[1:]).stat().st_size
for value,status in [('0-10',206),('-15',206),('999999999-',416),('50-20',416)]:
    try:
        r=req.urlopen(req.Request(url+'/audio/001.mp3',headers={'Range':'bytes='+value}))
        assert r.status==status
        assert r.read()==(Path('audio/001.mp3').read_bytes()[:11] if value=='0-10' else Path('audio/001.mp3').read_bytes()[-15:])
    except urllib.error.HTTPError as e: assert e.code==status
try:
    req.urlopen(url+'/audio/888.mp3')
    assert False
except urllib.error.HTTPError as e:assert e.code==404
print('100 tracks, 100 covers, 206/416/404 OK')
with sync_playwright() as pw:
    b=pw.chromium.launch(executable_path='/usr/bin/chromium' if Path('/usr/bin/chromium').exists() else None,args=['--no-sandbox'])
    p=b.new_page()
    errors=[]
    p.on('pageerror',lambda e: errors.append(str(e)))
    p.set_default_timeout(7000)
    p.goto(url)
    p.wait_for_selector('.row')
    p.fill('#query','WORDSMITH')
    assert p.locator('.row').count()==1
    p.fill('#query','')
    p.click('[data-genre="Биты"]')
    assert p.locator('.row').count()==20
    p.click('[data-genre=""]')
    p.click('#play')
    p.wait_for_function('document.querySelector("audio").currentTime>0.2')
    p.click('#play')
    assert p.eval_on_selector('audio','a=>a.paused')
    p.eval_on_selector('#seek','s=>{s.value=500;s.dispatchEvent(new Event("input"))}')
    p.click('#play')
    p.wait_for_function('document.querySelector("audio").currentTime>80')
    p.click('[data-id="1"] [data-like]')
    p.click('[data-more="3"]')
    p.click('#popup button')
    p.click('#next')
    p.wait_for_function('document.querySelector("audio").src.endsWith("004.mp3") && !document.querySelector("audio").paused')
    p.click('[data-tab="recent"]')
    p.wait_for_selector('[data-id="4"]')
    p.reload()
    p.click('[data-tab="fav"]')
    p.wait_for_selector('[data-id="1"]')
    p.click('#add')
    p.set_input_files('#files','audio/001.mp3')
    p.wait_for_selector('[data-id^="local-"]')
    p.reload()
    p.click('[data-tab="own"]')
    p.click('.name')
    p.wait_for_function('document.querySelector("audio").currentTime>0.2')
    p.set_viewport_size({'width':360,'height':750})
    p.click('nav [data-tab="all"]')
    p.click('#right');p.click('#listen')
    p.wait_for_function('document.querySelector("audio").currentTime>0.2')
    assert p.evaluate('document.documentElement.scrollWidth<=360')
    assert len(p.context.pages)==1 and not errors,errors
    print('Browser OK')
