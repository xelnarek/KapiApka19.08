const fs = require('fs');
const html = fs.readFileSync('app/KapiKluska_Web_Admin_Standalone.html', 'utf8');
let jsOutput = "const fs = require('fs');\n";
jsOutput += "const htmlContent = `" + html.replace(/`/g, '\\`').replace(/\$/g, '\\$') + "`;\n";
jsOutput += "fs.writeFileSync('./app/KapiKluska_Web_Admin_Standalone.html', htmlContent, 'utf8');\n";
fs.writeFileSync('app/build_glass_wms.js', jsOutput, 'utf8');
