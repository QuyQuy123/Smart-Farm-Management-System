"""Colour-preserving document views for photographed handwritten sales slips."""
import io

import cv2
import numpy as np
from PIL import Image


def _jpeg(image: Image.Image) -> bytes:
    output = io.BytesIO()
    image.save(output, format="JPEG", quality=95)
    return output.getvalue()


def rectify_page(image: Image.Image) -> tuple[Image.Image, bool]:
    """Only rectify a large outer page, never a smaller internal table rectangle."""
    rgb = np.asarray(image)
    height, width = rgb.shape[:2]
    scale = min(1.0, 1200 / max(width, height))
    small = cv2.resize(rgb, None, fx=scale, fy=scale)
    gray = cv2.cvtColor(small, cv2.COLOR_RGB2GRAY)
    edges = cv2.Canny(cv2.GaussianBlur(gray, (5, 5), 0), 30, 100)
    edges = cv2.morphologyEx(edges, cv2.MORPH_CLOSE, np.ones((5, 5), np.uint8))
    contours, _ = cv2.findContours(edges, cv2.RETR_LIST, cv2.CHAIN_APPROX_SIMPLE)
    for contour in sorted(contours, key=cv2.contourArea, reverse=True)[:12]:
        fraction = cv2.contourArea(contour) / (small.shape[0] * small.shape[1])
        if not 0.55 <= fraction <= 0.97:
            continue
        quad = cv2.approxPolyDP(contour, 0.02 * cv2.arcLength(contour, True), True)
        if len(quad) != 4 or not cv2.isContourConvex(quad):
            continue
        points = quad.reshape(4, 2).astype(np.float32) / scale
        sums = points.sum(axis=1)
        differences = np.diff(points, axis=1).ravel()
        ordered = np.array([points[np.argmin(sums)], points[np.argmin(differences)],
                            points[np.argmax(sums)], points[np.argmax(differences)]], dtype=np.float32)
        if len(np.unique(ordered, axis=0)) != 4:
            continue
        tl, tr, br, bl = ordered
        page_width = int(max(np.linalg.norm(tr - tl), np.linalg.norm(br - bl)))
        page_height = int(max(np.linalg.norm(bl - tl), np.linalg.norm(br - tr)))
        if page_height < height * 0.80 or page_width < width * 0.50 or not 1.10 <= page_height / max(page_width, 1) <= 2.2:
            continue
        target = np.array([[0, 0], [page_width - 1, 0], [page_width - 1, page_height - 1], [0, page_height - 1]], dtype=np.float32)
        transform = cv2.getPerspectiveTransform(ordered, target)
        warped = cv2.warpPerspective(rgb, transform, (page_width, page_height), flags=cv2.INTER_CUBIC,
                                     borderMode=cv2.BORDER_REPLICATE)
        return Image.fromarray(warped), True
    return image, False


def _has_uneven_lighting(image: Image.Image) -> bool:
    gray = np.asarray(image.convert("L").resize((240, 320)))
    backgrounds = [float(np.percentile(tile, 90))
                   for row in np.array_split(gray, 4) for tile in np.array_split(row, 3, axis=1)]
    return max(backgrounds) - min(backgrounds) > 28


def _enhance_colour(image: Image.Image) -> Image.Image:
    rgb = np.asarray(image)
    lab = cv2.cvtColor(rgb, cv2.COLOR_RGB2LAB)
    light, a, b = cv2.split(lab)
    background = cv2.GaussianBlur(light, (0, 0), 25)
    light = cv2.divide(light, np.maximum(background, 1), scale=225)
    light = cv2.createCLAHE(clipLimit=1.5, tileGridSize=(8, 8)).apply(light)
    return Image.fromarray(cv2.cvtColor(cv2.merge((light, a, b)), cv2.COLOR_LAB2RGB))


def build_handwriting_views(jpeg_bytes: bytes) -> tuple[list[tuple[str, bytes]], bool]:
    views = [("FULL_PAGE", jpeg_bytes)]
    with Image.open(io.BytesIO(jpeg_bytes)) as original:
        image = original.convert("RGB")
        if image.width < 600 or image.height < 800:
            return views, False
        image, rectified = rectify_page(image)
        photo = rectified or _has_uneven_lighting(image)
        if rectified:
            views.append(("RECTIFIED_PAGE", _jpeg(image)))
        width, height = image.size
        for label, top, bottom in [("TOP_HEADER_ZOOM", 0, 0.40),
                                   ("TABLE_TOP_ZOOM", 0.22, 0.55),
                                   ("TABLE_BOTTOM_ZOOM", 0.50, 0.82),
                                   ("BOTTOM_SUMMARY_ZOOM", 0.73, 1)]:
            crop = image.crop((0, int(height * top), width, int(height * bottom)))
            views.append((label, _jpeg(crop)))
            if photo and label in ("TOP_HEADER_ZOOM", "BOTTOM_SUMMARY_ZOOM"):
                views.append((label + "_ENHANCED", _jpeg(_enhance_colour(crop))))
    return views, photo
