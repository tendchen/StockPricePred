// Workaround for Safari 27.2 / iOS 27.2.x WebKit JIT tail-call bug
// (WebKit Bug 329421 / JetBrains CMP-10986).
// In strict mode (ES modules), once JavaScriptCore JIT-optimizes a function that
// tail-calls a WebAssembly export, f32/f64 arguments can be corrupted to NaN/0,
// resulting in a blank white canvas in Compose Multiplatform Web.
// Wrapping the call in `try { return ... } catch (e) { throw e }` removes tail
// position by spec and is preserved by Terser minification.

module.exports = function skikoNoTailCallLoader(source) {
  let count = 0;

  // 1. skiko.mjs ES export wrappers:
  //    export let X = (...a) => (X = loadedWasm._["X"])(...a)
  let out = source.replace(
    /\(\.\.\.a\)\s*=>\s*(\(([A-Za-z0-9_$]+)\s*=\s*loadedWasm\._\["\2"\]\)\(\.\.\.a\))/g,
    (_, call) => {
      count++;
      return `(...a) => { try { return ${call}; } catch (e) { throw e; } }`;
    }
  );

  // 2. Emscripten lazy export wrappers inside skiko.mjs:
  //    =(a0,a1)=>(X=Module["X"]=wasmExports["X"])(a0,a1)
  //    =a0=>(X=Module["X"]=wasmExports["X"])(a0)
  //    =()=>(X=wasmExports["X"])()
  out = out.replace(
    /=(\([^()]*\)|[A-Za-z_$][A-Za-z0-9_$]*)=>(\([A-Za-z0-9_$]+=(?:Module\["[^"]+"\]=)?wasmExports\["[^"]+"\]\)\([^()]*\))/g,
    (_, params, call) => {
      count++;
      return `=${params}=>{try{return ${call}}catch(e){throw e}}`;
    }
  );

  // 3. Kotlin/Wasm closure trampolines in *.uninstantiated.mjs / *.import-object.mjs:
  //    (p0) => wasmExports['__callFunction_((Double)->Unit)'](f, p0)
  out = out.replace(
    /(\([^()]*\))\s*=>\s*(wasmExports\[['"][^'"]+['"]\]\([^()]*\))/g,
    (_, params, call) => {
      count++;
      return `${params} => { try { return ${call}; } catch (e) { throw e; } }`;
    }
  );

  const resourcePath = this.resourcePath || "";
  if (/[\\/]skiko\.mjs$/.test(resourcePath) && count === 0) {
    throw new Error(
      `skiko-no-tail-call-loader: matched 0 wrappers in ${resourcePath}. ` +
        `Check skiko.mjs codegen before disabling this guard.`
    );
  }

  return out;
};
