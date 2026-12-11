package org.emoflon.gips.core;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.eclipse.emf.ecore.EClass;

public class GlobalTypeAccessIndexer {

	private static GlobalTypeAccessIndexer instance;

	private GlobalTypeAccessIndexer() {
	}

	public static synchronized GlobalTypeAccessIndexer getInstance() {
		if (instance == null) {
			instance = new GlobalTypeAccessIndexer();
		}
		return instance;
	}

	private final Map<EClass, TypeAccessIndexer> type2indexer = new ConcurrentHashMap<>();

	public void terminate() {
		type2indexer.values().forEach(TypeAccessIndexer::terminate);
		type2indexer.clear();
	}

	public TypeAccessIndexer getOrCreateIndexer(final EClass type, final TypeIndexer typeIndexer) {
		Objects.requireNonNull(type);
		Objects.requireNonNull(typeIndexer);
		return type2indexer.computeIfAbsent(type, t -> new TypeAccessIndexer(t, typeIndexer));
	}
}