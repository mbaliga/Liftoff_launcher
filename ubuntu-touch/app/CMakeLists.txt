cmake_minimum_required(VERSION 3.16)
project(liftoff NONE)

# Pure QML, so one package for every processor. Clickable (builder pure-qml-cmake) fills @CLICK_ARCH@ and @CLICK_FRAMEWORK@ in.
install(FILES manifest.json.in RENAME manifest.json DESTINATION ${CMAKE_INSTALL_PREFIX})
install(FILES liftoff.apparmor liftoff.desktop DESTINATION ${CMAKE_INSTALL_PREFIX})
install(DIRECTORY qml assets DESTINATION ${CMAKE_INSTALL_PREFIX})
