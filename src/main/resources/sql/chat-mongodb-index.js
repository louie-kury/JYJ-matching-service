// Run manually in the dedicated chat database after reviewing existing collection and duplicates.
// Existing documents need a separately planned sequence migration before this index is applied.
db.chat_messages.createIndex({ roomId: 1, sequence: 1 }, { name: 'chat_room_sequence', unique: true });
