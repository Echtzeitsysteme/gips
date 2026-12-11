package org.emoflon.gips.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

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

	private final Map<EClass, TypeAccessIndexer> type2indexer = Collections.synchronizedMap(new LinkedHashMap<>());

	public void terminate() {
		type2indexer.values().forEach(indexer -> {
			indexer.terminate();
		});
		type2indexer.clear();
	}

	public TypeAccessIndexer getIndexer(final EClass type) {
		Objects.requireNonNull(type);
		return type2indexer.get(type);
	}

	public synchronized void createIndexer(final EClass type) {
		Objects.requireNonNull(type);
		if (!type2indexer.containsKey(type)) {
			type2indexer.put(type, new TypeAccessIndexer());
		}
	}

}
