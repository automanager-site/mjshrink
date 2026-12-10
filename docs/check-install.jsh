// Installation check for mjshrink (see the "getting started" section of README.md).
// This file is ASCII only, so that it works whatever the console / default encoding is.
//
//   jshell --class-path <mjshrink-core jar>;<mjshrink-data jar> docs\check-install.jsh
//
// Success: a line starting with "OK" (U+9AD9 U+6A4B is converted to U+9AD8 U+6A4B).

var shrinker = site.automanager.mjshrink.MjShrinker.getDefault();
var r = shrinker.shrink("\u9AD9\u6A4B");
System.out.println(r.text().equals("\u9AD8\u6A4B")
        ? "OK mjshrink " + r.replacements().get(0).mjName().orElseThrow() + " -> U+9AD8, shrinkMap " + shrinker.dataProperties().get("shrinkMap.version")
        : "NG " + r);
/exit
