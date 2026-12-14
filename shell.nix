{ pkgs ? import <nixpkgs> {} }:

# JavaFX z Mavenu načítava GTK a knižnice X11 dynamicky.
pkgs.mkShell {
  packages = with pkgs; [ jdk21 maven python3 ];
  JAVA_HOME = "${pkgs.jdk21}";
  LD_LIBRARY_PATH = pkgs.lib.makeLibraryPath (with pkgs; [
    gtk3 glib pango cairo gdk-pixbuf freetype fontconfig libglvnd
    libx11 libxext libxi libxtst libxrender libxrandr libxxf86vm
    libxfixes libxcursor libxinerama libxcomposite
  ]);
}
