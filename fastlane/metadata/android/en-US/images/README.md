# images/

`icon.png` (512 x 512) is the launcher icon's artwork, ready to upload.

Still needed, and only possible on a phone:

- `featureGraphic.png`: 1024 x 500, no transparency.
- `phoneScreenshots/`: 2 to 8 pictures, no transparency. Portrait 9:16 (1080 x 1920) or landscape 16:9 (1920 x 1080); the same
  orientation for all of them looks best in the listing.

Good first pictures: Glance with music playing; a page with folders and a widget; Radar with results; Comms; the drawer dial; the
corners editor. Turn off real notifications first, or use a second user on the phone: the pictures must not show anyone's messages or contacts.

    adb exec-out screencap -p > shot.png
    magick shot.png -background black -alpha remove -alpha off phoneScreenshots/01.png
