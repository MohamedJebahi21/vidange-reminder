import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import http from 'node:http'
import path from 'node:path'
import { pathToFileURL } from 'node:url'
// Optional browser validation tool; does not add a production dependency.
const { chromium } = await import(pathToFileURL(process.env.VIDANGE_PLAYWRIGHT_MODULE).href)
const root = path.resolve('dist')
const mime = { '.html':'text/html', '.js':'text/javascript', '.css':'text/css', '.json':'application/json', '.webmanifest':'application/manifest+json', '.png':'image/png', '.svg':'image/svg+xml' }
const server = http.createServer(async (req,res) => {
  try {
    const pathname = decodeURIComponent(new URL(req.url, 'http://localhost').pathname)
    const filename = path.resolve(root, '.' + (pathname === '/' ? '/index.html' : pathname))
    if (!filename.startsWith(root + path.sep)) { res.writeHead(403).end(); return }
    const body = await fs.readFile(filename)
    res.writeHead(200, { 'Content-Type': mime[path.extname(filename)] || 'application/octet-stream', 'Cache-Control': 'no-cache' }).end(body)
  } catch { res.writeHead(404).end() }
})
await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
const browser = await chromium.launch({ channel: 'msedge', headless: true })
const context = await browser.newContext({ viewport:{ width:390,height:844 }, isMobile:true, hasTouch:true, locale:'fr-FR' })
const page = await context.newPage()
page.setDefaultTimeout(8000)
const errors = []
page.on('pageerror', e => errors.push(e.message))
const appState = () => page.evaluate(() => JSON.parse(localStorage.getItem('vidange-reminder-state-v1')))
const nav = name => page.locator('.bottom-nav').getByRole('button', { name, exact:true }).click()
try {
  await page.goto('http://127.0.0.1:' + server.address().port)
  await page.getByRole('button', { name:'Commencer', exact:true }).click()
  const dialog = page.getByRole('dialog')
  await dialog.getByLabel('Nom du véhicule', { exact:true }).fill('Integration Peugeot')
  await dialog.getByLabel('Marque', { exact:true }).fill('Peugeot')
  await dialog.getByLabel('Modèle', { exact:true }).fill('208')
  await dialog.getByLabel('Kilométrage actuel', { exact:true }).fill('19000')
  await dialog.getByRole('button', { name:'Enregistrer', exact:true }).click()
  await page.getByRole('button', { name:/Enregistrer une vidange/ }).first().click()
  await dialog.getByLabel('Date', { exact:true }).fill('2026-12-01')
  await dialog.getByLabel('Kilométrage', { exact:true }).fill('10000')
  await dialog.getByRole('button', { name:'Enregistrer', exact:true }).click()
  await page.getByRole('button', { name:/Kilométrage mis à jour/ }).first().click()
  await dialog.locator('input').fill('18000')
  assert(await dialog.getByRole('button', { name:'Mettre à jour', exact:true }).isDisabled())
  await dialog.locator('input').fill('19500')
  await dialog.getByRole('button', { name:'Mettre à jour', exact:true }).click()
  await page.reload()
  assert.equal((await appState()).vehicles[0].currentMileage,19500)
  assert.equal((await appState()).records.length,1)
  assert.equal((await appState()).vehicles[0].initialMileage,19000)
  await nav('Véhicules')
  await page.getByText('Integration Peugeot', { exact:true }).last().waitFor()
  await nav('Historique')
  await page.getByText('5W-30', { exact:false }).first().waitFor()
  await nav('Réglages')
  await page.getByRole('button', { name:'Configurer', exact:true }).click()
  await page.getByLabel('Premier rappel', { exact:false }).fill('1500')
  await page.getByLabel('Deuxième rappel', { exact:false }).fill('750')
  await page.getByLabel('Rappel calendrier', { exact:false }).fill('20')
  await nav('Réglages')
  const english = page.getByRole('button', { name:'English', exact:true })
  await english.click()
  await nav('Settings')
  await page.getByRole('button', { name:'العربية', exact:true }).click()
  assert.equal(await page.locator('html').getAttribute('dir'),'rtl')
  await page.getByRole('button', { name:'Français', exact:true }).click()
  await nav('Accueil')
  for (const width of [360,390,430,768]) {
    await page.setViewportSize({width,height:844})
    assert(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), 'horizontal overflow at '+width)
  }
  await page.setViewportSize({width:390,height:844})
  await page.evaluate(() => navigator.serviceWorker.ready)
  await page.reload()
  await page.getByRole('heading', { name:'Prochaine vidange', exact:true }).waitFor()
  await context.setOffline(true)
  await page.reload()
  await page.getByRole('heading', { name:'Prochaine vidange', exact:true }).waitFor()
  assert.equal((await appState()).reminders.kmFirst,1500)
  await fs.mkdir('artifacts',{recursive:true})
  await page.locator('main').evaluate(async el => { await Promise.all(el.getAnimations({subtree:true}).filter(a => a.effect?.getTiming().iterations !== Infinity).map(a => a.finished)) })
  await page.screenshot({path:'artifacts/mobile-dashboard.png',fullPage:true})
  assert.deepEqual(errors,[])
  console.log('PASS: first-run vehicle creation, oil record, odometer validation, persistence, four tabs, custom reminders, French/English/Arabic RTL, 360/390/430/768px, offline reload; no uncaught JS errors.')
} catch(error) {
  await fs.mkdir('artifacts',{recursive:true}); await page.screenshot({path:'artifacts/mobile-failure.png',fullPage:true});
  console.log(await page.evaluate(() => [...document.querySelectorAll('[role=dialog], [role=dialog] button')].map(e => ({text:e.textContent?.slice(0,50),rect:e.getBoundingClientRect().toJSON(),scrollTop:e.scrollTop,scrollHeight:e.scrollHeight,overflow:getComputedStyle(e).overflow,pointer:getComputedStyle(e).pointerEvents, viewport:{w:innerWidth,h:innerHeight,visual:visualViewport?.height}}))));
  throw error
} finally { await browser.close(); await new Promise(resolve => server.close(resolve)) }
