# R8 keeps manifest components (activities, services, receivers, widget, tile) and Room's generated
# classes automatically. Nothing else here is accessed by reflection. If a release-only crash ever appears,
# add the missing class with -keep and rebuild.
