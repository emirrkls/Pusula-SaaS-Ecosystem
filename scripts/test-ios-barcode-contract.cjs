const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const read = p => fs.readFileSync(path.resolve(__dirname, '..', p), 'utf8');
const app = 'frontend-appstore/PusulaService/';

test('barcode transport uses one encoded query value and preserves authentication handling', () => {
  const service = read(app + 'Services/TicketService.swift');
  assert.match(service, /NetworkManager\.shared\.get\(BarcodeLookupPolicy.lookupPath\(for: code\)\)/);
  assert.doesNotMatch(service.slice(service.indexOf('static func lookupBarcode'), service.indexOf('static func getInventory')), /urlPathAllowed/);
  const policy = read(app + 'Core/Tickets/BarcodeScanState.swift');
  assert.match(policy, /\/api\/inventory\/barcode\?code=/);
  assert.match(policy, /addingPercentEncoding\(withAllowedCharacters: unreserved\)/);
  assert.match(read(app + 'Services/NetworkManager.swift'), /case 401:[\s\S]*reportUnauthorized/);
});

test('scanner pauses deliveries, rejects stale completions and never uses a delayed automatic reset', () => {
  const scanner = read(app + 'Views/Technician/BarcodeScannerView.swift');
  assert.match(scanner, /isScanningEnabled = false[\s\S]*onBarcodesDetected\?\(codes\)/);
  assert.match(scanner, /scanState\.begin\(\)/);
  assert.match(scanner, /scanState\.claimSubmission\(\)/);
  assert.match(scanner, /lookupTask\?\.cancel\(\)/);
  assert.match(scanner, /scanState\.invalidate\(\)/);
  assert.match(scanner, /Task\.checkCancellation\(\)/);
  assert.doesNotMatch(scanner, /asyncAfter|scannedCode != code/);
  const catalog = read(app + 'Views/Admin/CatalogView.swift');
  assert.match(catalog, /CameraPreview\(isScanningEnabled: detectedCode == nil && scanError == nil\)/);
  assert.match(catalog, /BarcodeLookupPolicy\.singleCode\(from: codes\)/);
});

test('offline barcode UI tests cannot enable a production session or release fixture', () => {
  const fixture = read(app + 'ScreenshotSupport/BarcodeScannerFixture.swift');
  assert.match(fixture, /^#if DEBUG/);
  assert.match(fixture, /#if targetEnvironment\(simulator\)/);
  assert.match(fixture, /AppStoreScreenshotMode\.isEnabled &&/);
  assert.doesNotMatch(fixture, /KeychainHelper|setToken|AuthService|NetworkManager/);
  const tests = read('frontend-appstore/PusulaServiceScreenshots/BarcodeScannerFlowTests.swift');
  for (const scenario of ['UnknownAndQR', 'MultipleCodesAndZeroStock', 'TransportFailure', 'DismissedSlowLookup', 'ActiveCancellation']) {
    assert.match(tests, new RegExp('func test' + scenario));
  }
});
