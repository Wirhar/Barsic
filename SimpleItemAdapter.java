package com.my.rnbarsic;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import libcore.util.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class SimpleItemAdapter extends RecyclerView.Adapter<SimpleItemAdapter.ViewHolder> {
	private List<HistoryItem> items;
	private OnItemClickListener listener;
	private ParserLogger logger;
	
	public interface OnItemClickListener { void onItemClick(int position); }
	public void setOnItemClickListener(OnItemClickListener listener) { this.listener = listener; }
	
	public SimpleItemAdapter(List<HistoryItem> items) {
		this.items = items;
	}
	
	private void initLogger(Context context) {
		if (logger == null && context != null) {
			logger = new ParserLogger(context, "SimpleItemAdapter");
			logger.log("Adapter created with " + items.size() + " items");
		}
	}
	
	@NonNull @Override
	public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
		Context context = parent.getContext();
		initLogger(context);
		View view = LayoutInflater.from(context).inflate(R.layout.item_simple_url, parent, false);
		return new ViewHolder(view);
	}
	
	@Override
	public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
		HistoryItem item = items.get(position);
		String title = (item.getTitle() != null && !item.getTitle().isEmpty()) ? item.getTitle() : item.getUrl();
		holder.title.setText(title);
		holder.url.setText(item.getUrl());
		holder.itemView.setOnClickListener(v -> { if (listener != null) listener.onItemClick(position); });
		if (logger != null) logger.log("Bound item " + position + ": " + title);
	}
	
	@Override public int getItemCount() { return items.size(); }
	
	static class ViewHolder extends RecyclerView.ViewHolder {
		TextView title, url;
		ViewHolder(View v) { super(v); title = v.findViewById(R.id.item_title); url = v.findViewById(R.id.item_url); }
	}
}