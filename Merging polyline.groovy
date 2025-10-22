
/// Merge polyline annotations in qupath:

// Try this
import qupath.lib.objects.PathObjects
import qupath.lib.roi.ROIs
import javax.swing.SwingUtilities

def sel = getSelectedObjects().findAll { it.isAnnotation() && it.getROI().isLine() }

if (sel.size() < 2) {
    print "❌ Please select at least two polyline annotations.\n"
    return
}

// Ensure all are on the same image plane
def planes = sel.collect { it.getROI().getImagePlane() }.unique()
if (planes.size() > 1) {
    print "❌ Annotations are on different image planes.\n"
    return
}
def plane = planes[0]

// Get all polylines in selected order
def polylineData = sel.collect { ann ->
    [
        points: ann.getROI().getAllPoints(),
        object: ann
    ]
}

// --- NEW LOGIC: Decide if first polyline should be reversed based on second
def first = polylineData[0]
def second = polylineData[1]

def fStart = first.points[0]
def fEnd = first.points[-1]
def sStart = second.points[0]
def sEnd = second.points[-1]

// Measure distances from both ends of first to both ends of second
def d1 = fStart.distance(sStart)
def d2 = fStart.distance(sEnd)
def d3 = fEnd.distance(sStart)
def d4 = fEnd.distance(sEnd)

// Best connection is when fEnd connects to sStart
// So if fStart is closer to either, we reverse the first polyline
if (Math.min(d1, d2) < Math.min(d3, d4)) {
    first.points = first.points.reverse()
}

// --- Merge in selection order, always checking if next polyline should be reversed
def mergedPoints = new ArrayList<>(first.points)

for (int i = 1; i < polylineData.size(); i++) {
    def currentEnd = mergedPoints[-1]
    def next = polylineData[i]
    def pStart = next.points[0]
    def pEnd = next.points[-1]

    // Reverse if end is closer than start
    if (currentEnd.distance(pEnd) < currentEnd.distance(pStart)) {
        next.points = next.points.reverse()
        pStart = next.points[0]  // now updated
    }

    // Avoid duplicate point if very close
    if (currentEnd.distance(pStart) < 1.0) {
        mergedPoints.addAll(next.points.subList(1, next.points.size()))
    } else {
        mergedPoints.addAll(next.points)
    }
}

// Create new merged annotation
def xs = mergedPoints*.getX() as double[]
def ys = mergedPoints*.getY() as double[]
def mergedROI = ROIs.createPolylineROI(xs, ys, plane)
def newAnn = PathObjects.createAnnotationObject(mergedROI)
newAnn.setPathClass(sel[0].getPathClass())  // Inherit class
def hierarchy = getCurrentHierarchy()
hierarchy.addObject(newAnn)

// Remove originals
SwingUtilities.invokeAndWait {
    sel.each { ann ->
        boolean removed = hierarchy.removeObject(ann, true)
        if (!removed) {
            print "⚠️ Could not remove annotation: ${ann.getName() ?: 'Unnamed'}\n"
        }
    }
}

print "✅ Merged ${sel.size()} polylines (selection order), with optimal edge matching.\n"
